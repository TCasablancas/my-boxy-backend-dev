package com.myboxydev.dev;

import com.myboxydev.dev.service.payment.PixPaymentGateway.InvalidWebhookException;
import com.myboxydev.dev.service.payment.PixPaymentGateway.PaymentEvent;
import com.myboxydev.dev.service.payment.StripePixClient;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripePixClientWebhookTests {
  private static final String SECRET = "whsec_payments_test";
  private final StripePixClient client = new StripePixClient("sk_test_x", SECRET);

  private static String sign(String payload, String secret) throws Exception {
    long timestamp = System.currentTimeMillis() / 1000;
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(
            mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)));
  }

  private static String event(String type, String object) {
    return """
            {"id":"evt_9","object":"event","api_version":"2024-10-28.acacia","type":"%s","data":{"object":%s}}"""
            .formatted(type, object);
  }

  @Test
  void succeededCarriesIntentAndCharge() throws Exception {
    String payload = event("payment_intent.succeeded",
            "{\"id\":\"pi_1\",\"object\":\"payment_intent\",\"latest_charge\":\"ch_1\",\"status\":\"succeeded\"}");

    assertThat(client.parseWebhook(payload, sign(payload, SECRET)))
            .contains(new PaymentEvent("evt_9", PaymentEvent.SUCCEEDED, "pi_1", "ch_1"));
  }

  @Test
  void otherEventsAreIgnored() throws Exception {
    String payload = event("charge.succeeded", "{\"id\":\"ch_1\",\"object\":\"charge\"}");
    assertThat(client.parseWebhook(payload, sign(payload, SECRET))).isEmpty();
  }

  @Test
  void badSignatureOrMissingSecretIsRejected() throws Exception {
    String payload = event("payment_intent.canceled", "{\"id\":\"pi_1\",\"object\":\"payment_intent\"}");
    assertThatThrownBy(() -> client.parseWebhook(payload, sign(payload, "whsec_other")))
            .isInstanceOf(InvalidWebhookException.class);
    assertThatThrownBy(() -> new StripePixClient("sk_test_x", "").parseWebhook(payload, sign(payload, SECRET)))
            .isInstanceOf(InvalidWebhookException.class);
  }
}
