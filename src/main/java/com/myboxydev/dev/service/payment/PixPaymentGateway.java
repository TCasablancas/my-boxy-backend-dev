package com.myboxydev.dev.service.payment;

import java.time.Instant;
import java.util.Optional;

/** Cobrança Pix na Stripe (conta da plataforma). Valores em centavos. */
public interface PixPaymentGateway {

  /** PaymentIntent Pix já confirmado, com o QR para mostrar ao comprador. */
  record PixCharge(String paymentIntentId, String copiaECola, String qrImageUrl, Instant expiresAt) {}

  /** Evento de PaymentIntent recebido no webhook da plataforma. */
  record PaymentEvent(String eventId, String type, String paymentIntentId, String chargeId) {
    public static final String SUCCEEDED = "payment_intent.succeeded";
    public static final String FAILED = "payment_intent.payment_failed";
    public static final String CANCELED = "payment_intent.canceled";
  }

  class InvalidWebhookException extends RuntimeException {
    public InvalidWebhookException(String message) {
      super(message);
    }
  }

  /**
   * @param transferGroup agrupa as transferências futuras aos vendedores (id do pagamento)
   * @param idempotencyKey evita cobrança duplicada em retentativa
   */
  PixCharge createPix(long amountCents, String transferGroup, String receiptEmail, String idempotencyKey);

  /** Valida a assinatura; vazio para eventos que não interessam. */
  Optional<PaymentEvent> parseWebhook(String payload, String signatureHeader);
}
