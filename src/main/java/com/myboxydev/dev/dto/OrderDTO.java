package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Pedido (uma loja) visto pelo comprador ou pelo vendedor; campos de um lado ficam nulos no outro. */
public record OrderDTO(
        UUID id,
        String orderNumber,
        UUID storeId,
        String storeName,
        @Schema(allowableValues = {"PAID", "DELIVERED", "COMPLETED", "CANCELLED", "PENDING"}) String status,
        @Schema(allowableValues = {"PREPARING", "SHIPPED", "WAITING_HANDSHAKE", "DELIVERED", "HANDSHAKE_COMPLETED", "CANCELLED"})
        String shippingStatus,
        @Schema(allowableValues = {"SHIPPING_CARRIER", "HANDSHAKE_LOCAL", "PICKUP_LOCAL"}) String deliveryType,
        BigDecimal subtotal,
        BigDecimal shipping,
        @Schema(description = "Taxa MyBoxy (só para o comprador)", nullable = true) BigDecimal platformFee,
        BigDecimal total,
        @Schema(description = "Quanto o vendedor recebe (só para o vendedor)", nullable = true) BigDecimal sellerNet,
        String shippingService,
        String trackingCode,
        Instant createdAt,
        Instant paidAt,
        Instant shippedAt,
        Instant deliveredAt,
        @Schema(description = "Quando o repasse fica disponível (recebimento + prazo)") Instant payoutAvailableAt,
        Instant transferredAt,
        @Schema(description = "Código que o comprador mostra ao vendedor na entrega em mãos/retirada (só para o comprador)")
        String handshakeCode,
        OrderAddress deliveryAddress,
        @Schema(description = "Endereço de retirada da loja (só para o comprador, em retirada)") OrderAddress pickupAddress,
        List<OrderLine> items
) {
  public record OrderAddress(String recipient, String street, String number, String complement,
                        String neighborhood, String city, String state, String postalCode) {}

  public record OrderLine(UUID productId, String name, String image, Integer quantity, BigDecimal unitPrice, BigDecimal total) {}
}
