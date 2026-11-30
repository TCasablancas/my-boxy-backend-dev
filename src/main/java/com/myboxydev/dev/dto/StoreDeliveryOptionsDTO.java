package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

/** Formas de entrega de uma loja do carrinho para o endereço do comprador. */
public record StoreDeliveryOptionsDTO(
        UUID storeId,
        String storeName,
        @Schema(description = "Cidade da loja (\"Cidade - UF\")", nullable = true) String storeCity,
        @Schema(description = "LOCAL: comprador na região do vendedor (só opções locais). DISTANT: só transportadoras",
                allowableValues = {"LOCAL", "DISTANT"}) String region,
        @Schema(description = "Vazia: a loja não entrega neste endereço") List<DeliveryOptionDTO> options,
        @Schema(description = "Opção marcada de início (SEDEX fora da região)", nullable = true) DeliveryOptionDTO defaultOption
) {}
