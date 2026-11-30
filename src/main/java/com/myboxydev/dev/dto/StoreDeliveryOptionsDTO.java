package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

/** O que cada loja do carrinho oferece de entrega para o endereço escolhido. */
public record StoreDeliveryOptionsDTO(
        UUID storeId,
        String storeName,
        @Schema(description = "Envia por transportadora") boolean carrier,
        @Schema(description = "Entrega em mãos (loja oferece e o comprador está na mesma cidade)") boolean handDelivery,
        @Schema(description = "Retirada na loja") boolean pickup,
        @Schema(description = "Cidade da loja (\"Cidade - UF\")") String storeCity
) {}
