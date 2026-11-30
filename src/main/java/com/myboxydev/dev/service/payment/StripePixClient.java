package com.myboxydev.dev.service.payment;

import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.PaymentIntentCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/**
 * Pix pela stripe-java. O PaymentIntent já vai confirmado ({@code confirm=true} com
 * {@code payment_method_data[type]=pix}): só assim a Stripe devolve o QR em
 * {@code next_action.pix_display_qr_code}.
 */
@Component
public class StripePixClient implements PixPaymentGateway {

  private static final Logger log = LoggerFactory.getLogger(StripePixClient.class);
  static final long PIX_EXPIRES_SECONDS = 30 * 60;
  private static final Set<String> HANDLED = Set.of(PaymentEvent.SUCCEEDED, PaymentEvent.FAILED, PaymentEvent.CANCELED);

  private final String secretKey;
  private final String webhookSecret;

  public StripePixClient(
          @Value("${app.integrations.stripe.secret-key}") String secretKey,
          @Value("${app.integrations.stripe.payments-webhook-secret:}") String webhookSecret
  ) {
    this.secretKey = secretKey == null ? "" : secretKey.trim();
    this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
  }

  @Override
  public PixCharge createPix(long amountCents, String transferGroup, String receiptEmail, String idempotencyKey) {
    if (secretKey.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Integração Stripe não configurada");
    }
    PaymentIntentCreateParams.Builder params = PaymentIntentCreateParams.builder()
            .setAmount(amountCents)
            .setCurrency("brl")
            .addPaymentMethodType("pix")
            .setPaymentMethodData(PaymentIntentCreateParams.PaymentMethodData.builder()
                    .setType(PaymentIntentCreateParams.PaymentMethodData.Type.PIX).build())
            .setConfirm(true)
            .setTransferGroup(transferGroup)
            .putMetadata("payment_id", transferGroup)
            .setPaymentMethodOptions(PaymentIntentCreateParams.PaymentMethodOptions.builder()
                    .setPix(PaymentIntentCreateParams.PaymentMethodOptions.Pix.builder()
                            .setExpiresAfterSeconds(PIX_EXPIRES_SECONDS).build())
                    .build());
    if (receiptEmail != null && !receiptEmail.isBlank()) params.setReceiptEmail(receiptEmail);
    try {
      PaymentIntent intent = new StripeClient(secretKey).paymentIntents()
              .create(params.build(), RequestOptions.builder().setIdempotencyKey(idempotencyKey).build());
      var qr = intent.getNextAction() == null ? null : intent.getNextAction().getPixDisplayQrCode();
      if (qr == null || qr.getData() == null) {
        log.warn("[Pix] PaymentIntent {} sem QR (status {})", intent.getId(), intent.getStatus());
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "A Stripe não devolveu o QR do Pix");
      }
      Instant expiresAt = qr.getExpiresAt() == null ? null : Instant.ofEpochSecond(qr.getExpiresAt());
      return new PixCharge(intent.getId(), qr.getData(), qr.getImageUrlPng(), expiresAt);
    } catch (StripeException exception) {
      log.warn("[Pix] falha ao criar cobrança: {} ({})", exception.getCode(), exception.getRequestId());
      HttpStatus status = exception.getStatusCode() != null && exception.getStatusCode() == 401
              ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
      throw new ResponseStatusException(status, "Não foi possível gerar o Pix", exception);
    }
  }

  @Override
  public Optional<PaymentEvent> parseWebhook(String payload, String signatureHeader) {
    if (webhookSecret.isBlank()) {
      log.error("[Pix] STRIPE_PAYMENTS_WEBHOOK_SECRET não configurado: webhook recusado");
      throw new InvalidWebhookException("Webhook não configurado");
    }
    Event event;
    try {
      event = Webhook.constructEvent(payload, signatureHeader, webhookSecret);
    } catch (SignatureVerificationException | RuntimeException exception) {
      throw new InvalidWebhookException("Assinatura inválida");
    }
    if (!HANDLED.contains(event.getType())) return Optional.empty();
    try {
      StripeObject object = event.getDataObjectDeserializer().deserializeUnsafe();
      if (!(object instanceof PaymentIntent intent)) return Optional.empty();
      return Optional.of(new PaymentEvent(event.getId(), event.getType(), intent.getId(), intent.getLatestCharge()));
    } catch (Exception exception) {
      log.warn("[Pix] evento {} sem PaymentIntent legível: {}", event.getType(), exception.getClass().getSimpleName());
      return Optional.empty();
    }
  }
}
