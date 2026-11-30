package com.myboxydev.dev.service.payment;

import com.myboxydev.dev.domain.entity.PaymentEntity;
import com.myboxydev.dev.domain.entity.StripeEventEntity;
import com.myboxydev.dev.model.OrderItemModel;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.repository.CartRepository;
import com.myboxydev.dev.repository.OrderRepository;
import com.myboxydev.dev.repository.PaymentRepository;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.repository.StripeEventRepository;
import com.myboxydev.dev.service.payment.PixPaymentGateway.PaymentEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Webhook da conta da plataforma: confirma ou cancela o pagamento Pix e os pedidos dele.
 * Idempotente pelo id do evento ({@code stripe_events}) e pelo estado do pagamento.
 */
@Service
public class PaymentWebhookService {

  private static final Logger log = LoggerFactory.getLogger(PaymentWebhookService.class);

  private final PixPaymentGateway pix;
  private final StripeEventRepository stripeEventRepository;
  private final PaymentRepository paymentRepository;
  private final OrderRepository orderRepository;
  private final ProductRepository productRepository;
  private final CartRepository cartRepository;

  public PaymentWebhookService(PixPaymentGateway pix,
                               StripeEventRepository stripeEventRepository,
                               PaymentRepository paymentRepository,
                               OrderRepository orderRepository,
                               ProductRepository productRepository,
                               CartRepository cartRepository) {
    this.pix = pix;
    this.stripeEventRepository = stripeEventRepository;
    this.paymentRepository = paymentRepository;
    this.orderRepository = orderRepository;
    this.productRepository = productRepository;
    this.cartRepository = cartRepository;
  }

  /** Lança {@link PixPaymentGateway.InvalidWebhookException} com assinatura inválida (400). */
  @Transactional
  public void handle(String payload, String signatureHeader) {
    Optional<PaymentEvent> parsed = pix.parseWebhook(payload, signatureHeader);
    if (parsed.isEmpty()) return;
    PaymentEvent event = parsed.get();
    if (stripeEventRepository.existsById(event.eventId())) return;
    stripeEventRepository.save(new StripeEventEntity(event.eventId(), event.type()));

    Optional<PaymentEntity> found = paymentRepository.findByStripePaymentIntentId(event.paymentIntentId());
    if (found.isEmpty()) {
      log.warn("[PixWebhook] {} de PaymentIntent sem pagamento: {}", event.type(), event.paymentIntentId());
      return;
    }
    PaymentEntity payment = found.get();
    switch (event.type()) {
      case PaymentEvent.SUCCEEDED -> markPaid(payment, event.chargeId());
      case PaymentEvent.FAILED -> markClosed(payment, PaymentEntity.FAILED, "FAILED");
      case PaymentEvent.CANCELED -> markClosed(payment, PaymentEntity.EXPIRED, "CANCELLED");
      default -> { }
    }
  }

  private void markPaid(PaymentEntity payment, String chargeId) {
    if (PaymentEntity.PAID.equals(payment.getStatus())) return;
    OffsetDateTime now = OffsetDateTime.now();
    payment.setStatus(PaymentEntity.PAID);
    payment.setPaidAt(now);
    paymentRepository.save(payment);

    List<OrderModel> orders = orderRepository.findByPaymentIdOrderByOrderNumberAsc(payment.getId());
    for (OrderModel order : orders) {
      order.setPaymentStatus("APPROVED");
      order.setStatus("PAID");
      order.setPaidAt(now);
      order.setStripeChargeId(chargeId);
      for (OrderItemModel item : order.getItems()) {
        decrementStock(item.getProduct(), item.getQuantity());
        cartRepository.deleteItem(payment.getUserId(), item.getProduct().getId());
      }
    }
    orderRepository.saveAll(orders);
    log.info("[PixWebhook] pagamento {} confirmado ({} pedido(s))", payment.getId(), orders.size());
  }

  private void markClosed(PaymentEntity payment, String paymentStatus, String orderPaymentStatus) {
    if (!PaymentEntity.PENDING.equals(payment.getStatus())) return;
    OffsetDateTime now = OffsetDateTime.now();
    payment.setStatus(paymentStatus);
    paymentRepository.save(payment);
    List<OrderModel> orders = orderRepository.findByPaymentIdOrderByOrderNumberAsc(payment.getId());
    for (OrderModel order : orders) {
      order.setPaymentStatus(orderPaymentStatus);
      order.setStatus("CANCELLED");
      order.setCancelledAt(now);
    }
    orderRepository.saveAll(orders);
    log.info("[PixWebhook] pagamento {} encerrado: {}", payment.getId(), paymentStatus);
  }

  /** Pronta entrega baixa o estoque e sai de venda ao zerar; sob encomenda não tem estoque a baixar. */
  private void decrementStock(ProductModel product, int quantity) {
    Integer stock = product.getStockQuantity();
    if (stock == null || "MADE_TO_ORDER".equals(product.getSaleType())) return;
    int left = Math.max(0, stock - quantity);
    product.setStockQuantity(left);
    if (left == 0) product.setInStock(false);
    productRepository.save(product);
  }
}
