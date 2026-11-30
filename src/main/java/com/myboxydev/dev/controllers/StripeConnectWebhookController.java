package com.myboxydev.dev.controllers;

import com.myboxydev.dev.service.stripe.StripeConnectGateway.InvalidWebhookException;
import com.myboxydev.dev.service.stripe.StripeConnectService;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Entradas da Stripe que não vêm do app: webhook do Connect e as páginas de volta do
 * onboarding (return/refresh). Fora do contrato OpenAPI do app.
 */
@Hidden
@RestController
@RequiredArgsConstructor
public class StripeConnectWebhookController {
  private final StripeConnectService stripeConnectService;

  /** Eventos das contas conectadas. Corpo cru: a assinatura é calculada sobre os bytes exatos. */
  @PostMapping(value = "/api/stripe/webhooks/connect", consumes = MediaType.ALL_VALUE)
  public ResponseEntity<Void> connectWebhook(
          @RequestBody String payload,
          @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
    try {
      stripeConnectService.handleWebhook(payload, signature);
      return ResponseEntity.ok().build();
    } catch (InvalidWebhookException exception) {
      return ResponseEntity.badRequest().build();
    }
  }

  /** return_url: a Stripe volta para cá ao fim (ou saída) do cadastro. */
  @GetMapping(value = "/stripe/connect/return", produces = MediaType.TEXT_HTML_VALUE)
  public String onboardingReturn() {
    return page("Cadastro enviado", "Pode fechar esta janela e voltar ao app MyBoxy. "
            + "A situação dos seus recebimentos atualiza sozinha.");
  }

  /** refresh_url: o link expirou ou já foi usado. Um novo só pode ser pedido pelo app (exige login). */
  @GetMapping(value = "/stripe/connect/refresh", produces = MediaType.TEXT_HTML_VALUE)
  public String onboardingRefresh() {
    return page("Link expirado", "Feche esta janela e toque de novo em \"Ativar recebimentos\" no app MyBoxy.");
  }

  private static String page(String title, String message) {
    return """
            <!doctype html><html lang="pt-BR"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1"><title>%s · MyBoxy</title>
            <style>body{font-family:system-ui,sans-serif;margin:0;min-height:100vh;display:grid;place-items:center;
            background:#f6f6f4;color:#1f1f1f}main{max-width:420px;padding:24px;text-align:center}
            h1{font-size:22px}p{font-size:16px;line-height:1.5;color:#555}</style></head>
            <body><main><h1>%s</h1><p>%s</p></main></body></html>
            """.formatted(title, title, message);
  }
}
