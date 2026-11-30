package com.myboxydev.dev.controllers;

import com.myboxydev.dev.service.payment.PaymentWebhookService;
import com.myboxydev.dev.service.payment.PixPaymentGateway.InvalidWebhookException;
import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Webhook da conta da plataforma (pagamentos). Autenticado pela assinatura, não por JWT. */
@Hidden
@RestController
@RequiredArgsConstructor
public class StripePaymentsWebhookController {
  private final PaymentWebhookService paymentWebhookService;

  /** Corpo cru: a assinatura é calculada sobre os bytes exatos. */
  @PostMapping(value = "/api/stripe/webhooks/payments", consumes = MediaType.ALL_VALUE)
  public ResponseEntity<Void> paymentsWebhook(
          @RequestBody String payload,
          @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
    try {
      paymentWebhookService.handle(payload, signature);
      return ResponseEntity.ok().build();
    } catch (InvalidWebhookException exception) {
      return ResponseEntity.badRequest().build();
    }
  }
}
