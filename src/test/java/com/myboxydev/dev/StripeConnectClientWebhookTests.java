package com.myboxydev.dev;

import com.myboxydev.dev.service.stripe.StripeConnectClient;
import com.myboxydev.dev.service.stripe.StripeConnectGateway.InvalidWebhookException;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripeConnectClientWebhookTests {

  private static final String SECRET = "whsec_test_secret";

  private static String sign(String payload, String secret) throws Exception {
    long timestamp = System.currentTimeMillis() / 1000;
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    String signature = HexFormat.of().formatHex(
            mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)));
    return "t=" + timestamp + ",v1=" + signature;
  }

  private static String event(String type, String objectJson) {
    return """
            {"id":"evt_1","object":"event","api_version":"2024-10-28.acacia","type":"%s",
             "account":"acct_42","data":{"object":%s}}""".formatted(type, objectJson);
  }

  private final StripeConnectClient client = new StripeConnectClient("sk_test_x", SECRET);

  @Test
  void validAccountUpdatedReturnsAccountId() throws Exception {
    String payload = event("account.updated", "{\"id\":\"acct_42\",\"object\":\"account\"}");

    assertThat(client.accountUpdatedFromWebhook(payload, sign(payload, SECRET))).contains("acct_42");
  }

  @Test
  void otherEventsAreEmpty() throws Exception {
    String payload = event("payout.paid", "{\"id\":\"po_1\",\"object\":\"payout\"}");

    assertThat(client.accountUpdatedFromWebhook(payload, sign(payload, SECRET))).isEmpty();
  }

  @Test
  void wrongSignatureOrMissingHeaderIsRejected() throws Exception {
    String payload = event("account.updated", "{\"id\":\"acct_42\",\"object\":\"account\"}");

    assertThatThrownBy(() -> client.accountUpdatedFromWebhook(payload, sign(payload, "whsec_other")))
            .isInstanceOf(InvalidWebhookException.class);
    assertThatThrownBy(() -> client.accountUpdatedFromWebhook(payload, null))
            .isInstanceOf(InvalidWebhookException.class);
  }

  @Test
  void withoutSecretConfiguredIsRejected() {
    StripeConnectClient unconfigured = new StripeConnectClient("sk_test_x", "");

    assertThatThrownBy(() -> unconfigured.accountUpdatedFromWebhook("{}", "t=1,v1=x"))
            .isInstanceOf(InvalidWebhookException.class);
  }
}
