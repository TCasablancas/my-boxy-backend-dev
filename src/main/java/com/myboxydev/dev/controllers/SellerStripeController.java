package com.myboxydev.dev.controllers;

import com.myboxydev.dev.dto.StripeConnectStatusDTO;
import com.myboxydev.dev.dto.StripeLinkDTO;
import com.myboxydev.dev.service.stripe.StripeConnectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Recebimentos do vendedor (Stripe Connect). Exige token. */
@Tag(name = "SellerPayments")
@RestController
@RequestMapping(value = "/api/v1/me/seller/stripe", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class SellerStripeController {
  private final StripeConnectService stripeConnectService;

  @Operation(operationId = "getSellerStripeStatus", summary = "Situação dos recebimentos do vendedor")
  @ApiResponse(responseCode = "200", description = "Situação (NO_STORE se o usuário não tem loja)")
  @GetMapping("/status")
  public ResponseEntity<StripeConnectStatusDTO> status(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(stripeConnectService.status(userId(jwt)));
  }

  @Operation(operationId = "createSellerOnboardingLink",
          summary = "Link do cadastro de recebimentos na Stripe (cria a conta conectada na 1ª vez)")
  @ApiResponse(responseCode = "200", description = "Link de uso único; abrir no navegador in-app")
  @ApiResponse(responseCode = "409", description = "Usuário sem loja")
  @PostMapping("/onboarding-link")
  public ResponseEntity<StripeLinkDTO> onboardingLink(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(stripeConnectService.onboardingLink(userId(jwt)));
  }

  @Operation(operationId = "createSellerDashboardLink", summary = "Link do painel Express (repasses e banco)")
  @ApiResponse(responseCode = "200", description = "Link de uso único")
  @ApiResponse(responseCode = "409", description = "Sem loja ou cadastro não enviado")
  @PostMapping("/dashboard-link")
  public ResponseEntity<StripeLinkDTO> dashboardLink(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(stripeConnectService.dashboardLink(userId(jwt)));
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
