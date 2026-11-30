package com.myboxydev.dev.service.stripe;

import com.myboxydev.dev.service.stripe.StripeConnectGateway.AccountPrefill;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StripeConnectClientAccountTests {
  private static final AccountPrefill PREFILL =
          new AccountPrefill("ana@test.dev", "Ana", "Silva", "seller-1", "user-1");

  private HttpServer server;
  private final Map<String, String> captured = new HashMap<>();
  private int status = 200;
  private String responseBody = "{\"id\":\"acct_123\",\"object\":\"v2.core.account\"}";

  @BeforeEach
  void start() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      captured.put("method", exchange.getRequestMethod());
      captured.put("path", exchange.getRequestURI().getPath());
      captured.put("auth", exchange.getRequestHeaders().getFirst("Authorization"));
      captured.put("version", exchange.getRequestHeaders().getFirst("Stripe-Version"));
      captured.put("idempotency", exchange.getRequestHeaders().getFirst("Idempotency-Key"));
      captured.put("body", new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      byte[] out = responseBody.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Request-Id", "req_test");
      exchange.sendResponseHeaders(status, out.length);
      exchange.getResponseBody().write(out);
      exchange.close();
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private StripeConnectClient client() {
    return new StripeConnectClient("sk_test_x", "", HttpClient.newHttpClient(),
            "http://127.0.0.1:" + server.getAddress().getPort());
  }

  @Test
  void createsBrazilianExpressAccountWithAccountsV2() {
    String id = client().createAccount(PREFILL, "connect-account-seller-1");

    assertThat(id).isEqualTo("acct_123");
    assertThat(captured.get("method")).isEqualTo("POST");
    assertThat(captured.get("path")).isEqualTo("/v2/core/accounts");
    assertThat(captured.get("auth")).isEqualTo("Bearer sk_test_x");
    assertThat(captured.get("version")).isEqualTo(StripeConnectClient.ACCOUNTS_V2_VERSION);
    assertThat(captured.get("idempotency")).isEqualTo("connect-account-seller-1");

    JsonNode body = JsonMapper.builder().build().readTree(captured.get("body"));
    assertThat(body.path("dashboard").asString()).isEqualTo("express");
    assertThat(body.path("identity").path("country").asString()).isEqualTo("br");
    assertThat(body.path("identity").path("entity_type").asString()).isEqualTo("individual");
    assertThat(body.path("identity").path("individual").path("given_name").asString()).isEqualTo("Ana");
    assertThat(body.path("identity").path("individual").path("surname").asString()).isEqualTo("Silva");
    assertThat(body.path("defaults").path("responsibilities").path("fees_collector").asString()).isEqualTo("application");
    assertThat(body.path("defaults").path("responsibilities").path("losses_collector").asString()).isEqualTo("application");
    assertThat(body.path("configuration").path("merchant").path("capabilities").path("card_payments")
            .path("requested").asBoolean()).isTrue();
    assertThat(body.path("configuration").path("recipient").path("capabilities").path("stripe_balance")
            .path("stripe_transfers").path("requested").asBoolean()).isTrue();
    assertThat(body.path("metadata").path("seller_profile_id").asString()).isEqualTo("seller-1");
  }

  @Test
  void stripeErrorBecomes502AndBadKey503() {
    status = 400;
    responseBody = "{\"error\":{\"code\":\"capability_not_available_without_other_capability\"}}";
    assertThatThrownBy(() -> client().createAccount(PREFILL, "k"))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));

    status = 401;
    assertThatThrownBy(() -> client().createAccount(PREFILL, "k"))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
  }

  @Test
  void missingKeyIs503WithoutCallingStripe() {
    StripeConnectClient noKey = new StripeConnectClient("", "", HttpClient.newHttpClient(),
            "http://127.0.0.1:" + server.getAddress().getPort());
    assertThatThrownBy(() -> noKey.createAccount(PREFILL, "k"))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    assertThat(captured).isEmpty();
  }
}
