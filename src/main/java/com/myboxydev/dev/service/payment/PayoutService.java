package com.myboxydev.dev.service.payment;

import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.OrderRepository;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Repasse ao vendedor: pedido recebido há {@code app.payouts.hold-days} dias (padrão 7) ganha uma
 * transferência para a conta conectada da loja. Cada pedido em sua transação; falha fica para a
 * próxima rodada (a idempotência por pedido impede transferência dupla).
 */
@Service
public class PayoutService {

  private static final Logger log = LoggerFactory.getLogger(PayoutService.class);

  private final OrderRepository orderRepository;
  private final StoreRepository storeRepository;
  private final SellerProfileRepository sellerProfileRepository;
  private final TransferGateway transfers;
  private final TransactionTemplate transaction;
  private final Duration hold;
  private final Clock clock;

  public PayoutService(OrderRepository orderRepository,
                       StoreRepository storeRepository,
                       SellerProfileRepository sellerProfileRepository,
                       TransferGateway transfers,
                       TransactionTemplate transaction,
                       @Value("${app.payouts.hold-days:7}") long holdDays) {
    this.orderRepository = orderRepository;
    this.storeRepository = storeRepository;
    this.sellerProfileRepository = sellerProfileRepository;
    this.transfers = transfers;
    this.transaction = transaction;
    this.hold = Duration.ofDays(holdDays);
    this.clock = Clock.systemUTC();
  }

  /** Uma rodada: devolve quantos pedidos foram repassados. */
  public int runOnce() {
    OffsetDateTime cutoff = OffsetDateTime.now(clock).minus(hold);
    List<OrderModel> due = orderRepository.findByStatusAndStripeTransferIdIsNullAndDeliveredAtBefore("DELIVERED", cutoff);
    int done = 0;
    for (OrderModel candidate : due) {
      Boolean ok = transaction.execute(status -> payout(candidate.getId()));
      if (Boolean.TRUE.equals(ok)) done++;
    }
    if (!due.isEmpty()) log.info("[Payout] {} de {} pedido(s) repassados", done, due.size());
    return done;
  }

  private boolean payout(java.util.UUID orderId) {
    OrderModel order = orderRepository.findById(orderId).orElse(null);
    if (order == null || order.getStripeTransferId() != null || !"DELIVERED".equals(order.getStatus())) return false;
    Optional<String> account = storeRepository.findById(order.getStoreId())
            .map(StoreModel::getSellerProfileId)
            .flatMap(sellerProfileRepository::findById)
            .filter(seller -> Boolean.TRUE.equals(seller.getStripeOnboardingCompleted()))
            .map(SellerProfileEntity::getStripeAccountId);
    if (account.isEmpty()) {
      log.warn("[Payout] pedido {} sem conta de recebimento ativa; fica para depois", order.getOrderNumber());
      return false;
    }
    long cents = order.getSellerNetAmount().movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    try {
      String transferId = transfers.transfer(cents, account.get(),
              order.getPaymentId() == null ? null : order.getPaymentId().toString(),
              order.getStripeChargeId(), order.getOrderNumber(), "transfer-" + order.getId());
      order.setStripeTransferId(transferId);
      order.setTransferredAt(OffsetDateTime.now(clock));
      order.setStatus("COMPLETED");
      orderRepository.save(order);
      return true;
    } catch (RuntimeException exception) {
      // Já registrado pelo cliente; tenta de novo na próxima rodada
      return false;
    }
  }
}
