package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Situação dos recebimentos do vendedor (conta conectada da Stripe).
 *
 * <p>{@code status}:
 * <ul>
 *   <li>{@code NO_STORE}: o usuário ainda não tem loja (seller_profile).</li>
 *   <li>{@code NOT_STARTED}: tem loja, mas nunca abriu o cadastro na Stripe.</li>
 *   <li>{@code PENDING}: começou e não terminou o formulário.</li>
 *   <li>{@code ACTION_REQUIRED}: a Stripe pede mais dados (ver {@code pendingRequirements}).</li>
 *   <li>{@code IN_REVIEW}: enviou tudo; a Stripe está verificando.</li>
 *   <li>{@code ACTIVE}: pode receber transferências e repasses.</li>
 *   <li>{@code REJECTED}: a Stripe recusou ou bloqueou a conta.</li>
 * </ul>
 */
public record StripeConnectStatusDTO(
  @Schema(requiredMode = Schema.RequiredMode.REQUIRED,
          allowableValues = {"NO_STORE", "NOT_STARTED", "PENDING", "ACTION_REQUIRED", "IN_REVIEW", "ACTIVE", "REJECTED"})
  String status,
  @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean detailsSubmitted,
  @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean payoutsEnabled,
  @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean transfersActive,
  @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Quantos dados a Stripe ainda pede")
  int pendingRequirements
) {}
