package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** Uma forma de entrega possível para uma loja do carrinho. */
public record DeliveryOptionDTO(
        @Schema(allowableValues = {"CARRIER", "HAND_DELIVERY", "PICKUP", "SELLER_DELIVERY"}) String type,
        @Schema(description = "Serviço do Melhor Envio (só CARRIER)", nullable = true) String serviceId,
        @Schema(description = "Ex.: SEDEX, Entrega em mãos, Retirada na loja") String name,
        @Schema(description = "Transportadora (só CARRIER)", nullable = true) String company,
        BigDecimal price,
        @Schema(description = "Prazo em dias úteis (só CARRIER)", nullable = true) Integer deliveryDays
) {}
