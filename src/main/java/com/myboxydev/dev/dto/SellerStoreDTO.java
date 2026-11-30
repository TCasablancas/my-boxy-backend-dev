package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

/** Loja do usuário logado (perfil de vendedor). */
public record SellerStoreDTO(
        @Schema(description = "Id do vendedor (seller_profiles)") UUID id,
        @Schema(description = "Id da loja no catálogo (/api/stores/{id}); é a página pública da loja") UUID storeId,
        String name,
        @Schema(description = "Endereço da loja no app, já normalizado") String slug,
        @Schema(description = "Situação da curadoria. Hoje sempre APPROVED: não há fila de análise.",
                allowableValues = {"APPROVED", "IN_REVIEW", "NEEDS_ADJUSTMENT", "REJECTED"})
        String curationStatus,
        boolean isFounder,
        @Schema(description = "Posição entre os 100 fundadores; nulo depois do 100º") Integer founderNumber,
        boolean stripeOnboardingCompleted
) {}
