package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Link de uso único da Stripe (onboarding ou painel). Abrir no navegador in-app, nunca em WebView. */
public record StripeLinkDTO(
  @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String url,
  @Schema(description = "Quando o link expira (onboarding: poucos minutos). Nulo: sem prazo informado")
  Instant expiresAt
) {}
