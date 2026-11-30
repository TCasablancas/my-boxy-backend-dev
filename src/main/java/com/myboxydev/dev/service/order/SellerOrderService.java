package com.myboxydev.dev.service.order;

import com.myboxydev.dev.dto.OrderDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.OrderRepository;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.StoreRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Pedidos da loja do vendedor logado: listar e avançar a entrega. */
@Service
public class SellerOrderService {

  private final OrderRepository orderRepository;
  private final StoreRepository storeRepository;
  private final SellerProfileRepository sellerProfileRepository;
  private final Duration hold;

  public SellerOrderService(OrderRepository orderRepository,
                            StoreRepository storeRepository,
                            SellerProfileRepository sellerProfileRepository,
                            @Value("${app.payouts.hold-days:7}") long holdDays) {
    this.orderRepository = orderRepository;
    this.storeRepository = storeRepository;
    this.sellerProfileRepository = sellerProfileRepository;
    this.hold = Duration.ofDays(holdDays);
  }

  @Transactional(readOnly = true)
  public List<OrderDTO> list(UUID userId) {
    StoreModel store = requireStore(userId);
    return orderRepository.findByStoreIdAndStatusInOrderByCreatedAtDesc(store.getId(), BuyerOrderService.VISIBLE)
            .stream().map(order -> OrderMapper.forSeller(order, store, hold)).toList();
  }

  /** Transportadora: envio com rastreio obrigatório. */
  @Transactional
  public OrderDTO ship(UUID userId, UUID orderId, String trackingCode) {
    StoreModel store = requireStore(userId);
    OrderModel order = find(store, orderId);
    if (!OrderMapper.CARRIER.equals(order.getDeliveryType())) {
      throw new BusinessRuleException("Este pedido é de entrega em mãos ou retirada");
    }
    if (!"PREPARING".equals(order.getShippingStatus())) {
      throw new BusinessRuleException("Este pedido já foi enviado");
    }
    order.setTrackingCode(trackingCode.trim().toUpperCase());
    order.setShippingStatus("SHIPPED");
    order.setShippedAt(OffsetDateTime.now());
    orderRepository.save(order);
    return OrderMapper.forSeller(order, store, hold);
  }

  /**
   * Em mãos: "saiu para entrega" (aguarda o código). Retirada: "pronto para retirada" (aguarda o
   * código). Entrega própria: "saiu para entrega" (o comprador confirma o recebimento).
   */
  @Transactional
  public OrderDTO dispatch(UUID userId, UUID orderId) {
    StoreModel store = requireStore(userId);
    OrderModel order = find(store, orderId);
    if (OrderMapper.CARRIER.equals(order.getDeliveryType())) {
      throw new BusinessRuleException("Pedido por transportadora: marque como enviado com o rastreio");
    }
    if (!"PREPARING".equals(order.getShippingStatus())) {
      throw new BusinessRuleException("Este pedido já saiu para entrega ou está pronto para retirada");
    }
    order.setShippingStatus(OrderMapper.usesHandshake(order) ? "WAITING_HANDSHAKE" : "SHIPPED");
    order.setShippedAt(OffsetDateTime.now());
    orderRepository.save(order);
    return OrderMapper.forSeller(order, store, hold);
  }

  /**
   * Confere o código que o comprador mostra. Certo: entregue (começa o prazo do repasse).
   * Errado: conta a tentativa; depois de {@value #MAX_HANDSHAKE_ATTEMPTS} erros o pedido trava.
   */
  @Transactional(noRollbackFor = FieldValidationException.class)
  public OrderDTO validateHandshake(UUID userId, UUID orderId, String code) {
    StoreModel store = requireStore(userId);
    OrderModel order = find(store, orderId);
    if (!OrderMapper.usesHandshake(order)) {
      throw new BusinessRuleException("Este pedido não usa código: o comprador confirma o recebimento");
    }
    if (!"WAITING_HANDSHAKE".equals(order.getShippingStatus())) {
      throw new BusinessRuleException("Marque o pedido como saiu para entrega / pronto para retirada antes");
    }
    int attempts = order.getHandshakeAttempts() == null ? 0 : order.getHandshakeAttempts();
    if (attempts >= MAX_HANDSHAKE_ATTEMPTS) {
      throw new BusinessRuleException("Muitas tentativas com código errado. Fale com o suporte MyBoxy");
    }
    String expected = order.getHandshakeCode();
    if (expected == null || !java.security.MessageDigest.isEqual(expected.getBytes(), code.trim().getBytes())) {
      order.setHandshakeAttempts(attempts + 1);
      orderRepository.save(order);
      throw new FieldValidationException("code", "Código incorreto");
    }
    OffsetDateTime now = OffsetDateTime.now();
    order.setShippingStatus("HANDSHAKE_COMPLETED");
    order.setHandshakeValidatedAt(now);
    order.setDeliveredAt(now);
    order.setStatus("DELIVERED");
    orderRepository.save(order);
    return OrderMapper.forSeller(order, store, hold);
  }

  static final int MAX_HANDSHAKE_ATTEMPTS = 5;

  StoreModel requireStore(UUID userId) {
    return sellerProfileRepository.findByUserProfileId(userId)
            .flatMap(seller -> storeRepository.findBySellerProfileId(seller.getId()))
            .orElseThrow(() -> new BusinessRuleException("Você ainda não tem loja"));
  }

  OrderModel find(StoreModel store, UUID orderId) {
    return orderRepository.findByIdAndStoreId(orderId, store.getId())
            .filter(order -> BuyerOrderService.VISIBLE.contains(order.getStatus()))
            .orElseThrow(() -> new ResourceNotFoundException("Pedido não encontrado"));
  }
}
