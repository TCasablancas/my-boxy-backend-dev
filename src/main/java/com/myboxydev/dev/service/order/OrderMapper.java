package com.myboxydev.dev.service.order;

import com.myboxydev.dev.dto.OrderDTO;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.StoreModel;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;

/** Monta o {@link OrderDTO} para o comprador ou para o vendedor. */
final class OrderMapper {
  private OrderMapper() {}

  static final String CARRIER = "SHIPPING_CARRIER";
  static final String SELLER_DELIVERY = "SELLER_DELIVERY";

  /** Em mãos ou retirada: confirmados pelo código (handshake). */
  static boolean usesHandshake(OrderModel order) {
    return "HANDSHAKE_LOCAL".equals(order.getDeliveryType()) || "PICKUP_LOCAL".equals(order.getDeliveryType());
  }

  /** Transportadora ou entrega própria: o comprador confirma o recebimento. */
  static boolean buyerConfirms(OrderModel order) {
    return CARRIER.equals(order.getDeliveryType()) || SELLER_DELIVERY.equals(order.getDeliveryType());
  }

  static OrderDTO forBuyer(OrderModel order, StoreModel store, Duration hold, OrderDTO.OrderAddress pickup) {
    boolean showCode = usesHandshake(order)
            && "PAID".equals(order.getStatus())
            && order.getHandshakeValidatedAt() == null;
    return build(order, store, hold, true, showCode ? order.getHandshakeCode() : null, pickup);
  }

  static OrderDTO forSeller(OrderModel order, StoreModel store, Duration hold) {
    return build(order, store, hold, false, null, null);
  }

  private static OrderDTO build(OrderModel order, StoreModel store, Duration hold, boolean buyer,
                                String handshakeCode, OrderDTO.OrderAddress pickup) {
    return new OrderDTO(
            order.getId(),
            order.getOrderNumber(),
            order.getStoreId(),
            store == null ? null : store.getName(),
            order.getStatus(),
            order.getShippingStatus(),
            order.getDeliveryType(),
            order.getSubtotalAmount(),
            order.getShippingCost(),
            buyer ? order.getMarketplaceFeeAmount() : null,
            order.getTotalAmount(),
            buyer ? null : order.getSellerNetAmount(),
            order.getShippingCarrierName(),
            order.getTrackingCode(),
            instant(order.getCreatedAt()),
            instant(order.getPaidAt()),
            instant(order.getShippedAt()),
            instant(order.getDeliveredAt()),
            order.getDeliveredAt() == null ? null : order.getDeliveredAt().toInstant().plus(hold),
            instant(order.getTransferredAt()),
            handshakeCode,
            new OrderDTO.OrderAddress(order.getRecipientName(), order.getShippingStreet(), order.getShippingNumber(),
                    order.getShippingComplement(), order.getShippingNeighborhood(), order.getShippingCity(),
                    order.getShippingState(), order.getShippingPostalCode()),
            pickup,
            order.getItems().stream().map(item -> new OrderDTO.OrderLine(
                    item.getProduct() == null ? null : item.getProduct().getId(),
                    item.getProductNameSnapshot(),
                    item.getProductImage(),
                    item.getQuantity(),
                    item.getUnitPrice(),
                    item.getTotalPrice())).toList());
  }

  private static Instant instant(OffsetDateTime value) {
    return value == null ? null : value.toInstant();
  }
}
