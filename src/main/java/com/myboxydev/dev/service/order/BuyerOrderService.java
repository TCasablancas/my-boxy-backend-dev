package com.myboxydev.dev.service.order;

import com.myboxydev.dev.dto.OrderDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.OrderRepository;
import com.myboxydev.dev.repository.StoreRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Pedidos do comprador: listar, ver e confirmar o recebimento (transportadora). */
@Service
public class BuyerOrderService {

  /** Pedidos que o comprador vê: pagos em diante (pendentes e cancelados ficam no pagamento). */
  static final Set<String> VISIBLE = Set.of("PAID", "DELIVERED", "COMPLETED");

  private final OrderRepository orderRepository;
  private final StoreRepository storeRepository;
  private final PickupAddressResolver pickupAddressResolver;
  private final Duration hold;

  public BuyerOrderService(OrderRepository orderRepository,
                           StoreRepository storeRepository,
                           PickupAddressResolver pickupAddressResolver,
                           @Value("${app.payouts.hold-days:7}") long holdDays) {
    this.orderRepository = orderRepository;
    this.storeRepository = storeRepository;
    this.pickupAddressResolver = pickupAddressResolver;
    this.hold = Duration.ofDays(holdDays);
  }

  @Transactional(readOnly = true)
  public List<OrderDTO> list(UUID userId) {
    List<OrderModel> orders = orderRepository.findByUserIdAndStatusInOrderByCreatedAtDesc(userId, VISIBLE);
    Map<UUID, StoreModel> stores = storeRepository.findAllById(orders.stream().map(OrderModel::getStoreId).collect(Collectors.toSet()))
            .stream().collect(Collectors.toMap(StoreModel::getId, Function.identity()));
    return orders.stream().map(order -> OrderMapper.forBuyer(order, stores.get(order.getStoreId()), hold, null)).toList();
  }

  @Transactional(readOnly = true)
  public OrderDTO get(UUID userId, UUID orderId) {
    OrderModel order = find(userId, orderId);
    StoreModel store = storeRepository.findById(order.getStoreId()).orElse(null);
    return OrderMapper.forBuyer(order, store, hold, pickupAddressResolver.forOrder(order, store));
  }

  /** "Recebi meu pedido": só transportadora já enviada. Começa a contar o prazo do repasse. */
  @Transactional
  public OrderDTO confirmReceipt(UUID userId, UUID orderId) {
    OrderModel order = find(userId, orderId);
    if (!OrderMapper.CARRIER.equals(order.getDeliveryType())) {
      throw new BusinessRuleException("Na entrega em mãos ou retirada, o vendedor confirma com o seu código");
    }
    if (!"SHIPPED".equals(order.getShippingStatus())) {
      throw new BusinessRuleException("O pedido ainda não foi enviado");
    }
    OffsetDateTime now = OffsetDateTime.now();
    order.setShippingStatus("DELIVERED");
    order.setStatus("DELIVERED");
    order.setDeliveredAt(now);
    orderRepository.save(order);
    return get(userId, orderId);
  }

  private OrderModel find(UUID userId, UUID orderId) {
    return orderRepository.findByIdAndUserId(orderId, userId)
            .filter(order -> VISIBLE.contains(order.getStatus()))
            .orElseThrow(() -> new ResourceNotFoundException("Pedido não encontrado"));
  }
}
