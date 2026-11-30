package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Pagamento Pix do checkout e os pedidos que ele cobre. */
public record CheckoutPaymentDTO(
        UUID paymentId,
        @Schema(allowableValues = {"PENDING", "PAID", "FAILED", "EXPIRED"}) String status,
        BigDecimal total,
        @Schema(description = "Taxa MyBoxy incluída no total") BigDecimal platformFee,
        @Schema(description = "Código Pix copia e cola") String pixCopiaECola,
        @Schema(description = "Imagem PNG do QR Code (Stripe)") String pixQrImageUrl,
        Instant expiresAt,
        List<CheckoutOrder> orders
) {
  public record CheckoutOrder(String orderNumber, UUID storeId, String storeName, BigDecimal subtotal,
                      BigDecimal shipping, BigDecimal total, String shippingService) {}
}
