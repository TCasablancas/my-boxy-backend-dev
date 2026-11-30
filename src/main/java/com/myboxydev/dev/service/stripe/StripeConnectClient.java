package com.myboxydev.dev.service.stripe;

import com.stripe.StripeClient;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Account;
import com.stripe.model.AccountLink;
import com.stripe.model.Event;
import com.stripe.model.StripeObject;
import com.stripe.net.Webhook;
import com.stripe.param.AccountLinkCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Optional;

/**
 * Contas conectadas do marketplace: painel Express, plataforma paga as taxas da Stripe e assume
 * perdas (reembolso/disputa/saldo negativo), Stripe coleta os dados de KYC. Modelo de cobrança:
 * cobranças e transferências separadas.
 *
 * <p>Criação pela Accounts v2; demais chamadas pela v1 (stripe-java).
 * Docs: https://docs.stripe.com/connect/marketplace/tasks/create
 */
@Component
public class StripeConnectClient implements StripeConnectGateway {

  private static final Logger log = LoggerFactory.getLogger(StripeConnectClient.class);

  /** Versão da API para a Accounts v2 (o stripe-java 28 fixa 2024-10-28.acacia, sem a v2 de contas). */
  static final String ACCOUNTS_V2_VERSION = "2026-11-18.endive";
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private final String secretKey;
  private final String webhookSecret;
  private final HttpClient http;
  private final String apiBase;

  @Autowired
  public StripeConnectClient(
          @Value("${app.integrations.stripe.secret-key}") String secretKey,
          @Value("${app.integrations.stripe.connect-webhook-secret:}") String webhookSecret
  ) {
    this(secretKey, webhookSecret, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(),
            "https://api.stripe.com");
  }

  /** Para testes: aponta a chamada da Accounts v2 para outro host. */
  StripeConnectClient(String secretKey, String webhookSecret, HttpClient http, String apiBase) {
    this.secretKey = secretKey == null ? "" : secretKey.trim();
    this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
    this.http = http;
    this.apiBase = apiBase;
  }

  private StripeClient client() {
    if (secretKey.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Integração Stripe não configurada");
    }
    return new StripeClient(secretKey);
  }

  /**
   * Cria a conta pela Accounts v2 ({@code POST /v2/core/accounts}): plataformas novas não podem
   * mais criar pela v1. O stripe-java 28 não tem a v2 de contas, então a chamada é HTTP direta.
   * O resto (Account Links, consulta, login link, evento {@code account.updated}) segue na v1,
   * que aceita contas criadas pela v2.
   *
   * <p>No Brasil a capability de transferências ({@code recipient}) exige {@code card_payments}
   * ({@code merchant}); sem ela a Stripe responde {@code capability_not_available_without_other_capability}.
   */
  @Override
  public String createAccount(AccountPrefill prefill, String idempotencyKey) {
    if (secretKey.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Integração Stripe não configurada");
    }
    Map<String, Object> individual = new LinkedHashMap<>();
    individual.put("email", prefill.email());
    if (prefill.firstName() != null) individual.put("given_name", prefill.firstName());
    if (prefill.lastName() != null) individual.put("surname", prefill.lastName());

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("contact_email", prefill.email());
    body.put("dashboard", "express");
    body.put("identity", Map.of("country", "br", "entity_type", "individual", "individual", individual));
    body.put("defaults", Map.of("responsibilities",
            Map.of("fees_collector", "application", "losses_collector", "application")));
    body.put("configuration", Map.of(
            "merchant", Map.of("capabilities", Map.of("card_payments", Map.of("requested", true))),
            "recipient", Map.of("capabilities",
                    Map.of("stripe_balance", Map.of("stripe_transfers", Map.of("requested", true))))));
    body.put("metadata", Map.of("seller_profile_id", prefill.sellerProfileId(), "user_id", prefill.userId()));

    HttpRequest request = HttpRequest.newBuilder(URI.create(apiBase + "/v2/core/accounts"))
            .timeout(Duration.ofSeconds(30))
            .header("Authorization", "Bearer " + secretKey)
            .header("Stripe-Version", ACCOUNTS_V2_VERSION)
            .header("Idempotency-Key", idempotencyKey)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)))
            .build();
    HttpResponse<String> response;
    try {
      response = http.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (IOException exception) {
      log.warn("[StripeConnect] falha de rede ao criar conta conectada: {}", exception.getClass().getSimpleName());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível criar conta conectada na Stripe", exception);
    } catch (InterruptedException exception) {
      Thread.currentThread().interrupt();
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível criar conta conectada na Stripe", exception);
    }

    String requestId = response.headers().firstValue("Request-Id").orElse(null);
    JsonNode json = readJson(response.body());
    if (response.statusCode() / 100 != 2) {
      String code = json == null ? null : json.path("error").path("code").asString(null);
      log.warn("[StripeConnect] falha ao criar conta conectada: HTTP {} {} ({})", response.statusCode(), code, requestId);
      HttpStatus status = response.statusCode() == 401 ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
      throw new ResponseStatusException(status, "Não foi possível criar conta conectada na Stripe");
    }
    String id = json == null ? null : json.path("id").asString(null);
    if (id == null || id.isBlank()) {
      log.warn("[StripeConnect] conta criada sem id na resposta ({})", requestId);
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível criar conta conectada na Stripe");
    }
    return id;
  }

  private static JsonNode readJson(String body) {
    try {
      return body == null || body.isBlank() ? null : JSON.readTree(body);
    } catch (RuntimeException exception) {
      return null;
    }
  }

  @Override
  public OnboardingLink createOnboardingLink(String accountId, String refreshUrl, String returnUrl) {
    AccountLinkCreateParams params = AccountLinkCreateParams.builder()
            .setAccount(accountId)
            .setType(AccountLinkCreateParams.Type.ACCOUNT_ONBOARDING)
            .setRefreshUrl(refreshUrl)
            .setReturnUrl(returnUrl)
            .setCollectionOptions(AccountLinkCreateParams.CollectionOptions.builder()
                    .setFields(AccountLinkCreateParams.CollectionOptions.Fields.CURRENTLY_DUE)
                    .build())
            .build();
    try {
      AccountLink link = client().accountLinks().create(params);
      return new OnboardingLink(link.getUrl(), Instant.ofEpochSecond(link.getExpiresAt()));
    } catch (StripeException exception) {
      throw failure("criar link de onboarding", exception);
    }
  }

  @Override
  public AccountSnapshot retrieveAccount(String accountId) {
    try {
      Account account = client().accounts().retrieve(accountId);
      Account.Requirements requirements = account.getRequirements();
      return new AccountSnapshot(
              account.getId(),
              Boolean.TRUE.equals(account.getDetailsSubmitted()),
              Boolean.TRUE.equals(account.getPayoutsEnabled()),
              account.getCapabilities() == null ? null : account.getCapabilities().getTransfers(),
              requirements == null || requirements.getCurrentlyDue() == null ? List.of() : requirements.getCurrentlyDue(),
              requirements == null || requirements.getPastDue() == null ? List.of() : requirements.getPastDue(),
              requirements == null ? null : requirements.getDisabledReason()
      );
    } catch (StripeException exception) {
      throw failure("consultar conta conectada", exception);
    }
  }

  @Override
  public String createDashboardLink(String accountId) {
    try {
      return client().accounts().loginLinks().create(accountId).getUrl();
    } catch (StripeException exception) {
      throw failure("criar link do painel", exception);
    }
  }

  @Override
  public Optional<String> accountUpdatedFromWebhook(String payload, String signatureHeader) {
    if (webhookSecret.isBlank()) {
      log.error("[StripeConnect] STRIPE_CONNECT_WEBHOOK_SECRET não configurado: webhook recusado");
      throw new InvalidWebhookException("Webhook não configurado");
    }
    Event event;
    try {
      event = Webhook.constructEvent(payload, signatureHeader, webhookSecret);
    } catch (SignatureVerificationException | RuntimeException exception) {
      throw new InvalidWebhookException("Assinatura inválida");
    }
    if (!"account.updated".equals(event.getType())) return Optional.empty();
    // A versão da API do evento pode diferir da do SDK: deserializeUnsafe pega o id mesmo assim.
    // O estado real é relido da API depois, então só o id importa aqui.
    try {
      StripeObject object = event.getDataObjectDeserializer().deserializeUnsafe();
      return object instanceof Account account ? Optional.ofNullable(account.getId()) : Optional.empty();
    } catch (Exception exception) {
      log.warn("[StripeConnect] account.updated sem conta legível: {}", exception.getClass().getSimpleName());
      return Optional.empty();
    }
  }

  private static ResponseStatusException failure(String action, StripeException exception) {
    // Só código e request id: mensagens da Stripe podem ecoar dados do vendedor
    log.warn("[StripeConnect] falha ao {}: {} ({})", action, exception.getCode(), exception.getRequestId());
    HttpStatus status = exception.getStatusCode() != null && exception.getStatusCode() == 401
            ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.BAD_GATEWAY;
    return new ResponseStatusException(status, "Não foi possível " + action + " na Stripe", exception);
  }
}
