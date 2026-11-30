package com.myboxydev.dev.service.stripe;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Chamadas à Stripe usadas pelo onboarding do vendedor (Connect). Separado para o serviço
 * ser testado sem rede; a implementação real é {@link StripeConnectClient}.
 */
public interface StripeConnectGateway {

  /** Dados para pré-preencher a conta conectada (a Stripe não pede de novo). */
  record AccountPrefill(String email, String firstName, String lastName, String sellerProfileId, String userId) {}

  /** Estado da conta conectada que importa para o app. */
  record AccountSnapshot(
          String id,
          boolean detailsSubmitted,
          boolean payoutsEnabled,
          String transfersCapability,
          List<String> currentlyDue,
          List<String> pastDue,
          String disabledReason
  ) {}

  record OnboardingLink(String url, Instant expiresAt) {}

  /** Cria a conta conectada (Express, BR, plataforma paga taxas e assume perdas). Devolve o id acct_... */
  String createAccount(AccountPrefill prefill, String idempotencyKey);

  OnboardingLink createOnboardingLink(String accountId, String refreshUrl, String returnUrl);

  AccountSnapshot retrieveAccount(String accountId);

  /** Link de uso único para o painel Express do vendedor (repasses, dados bancários). */
  String createDashboardLink(String accountId);

  /**
   * Valida a assinatura do webhook e devolve o id da conta de um {@code account.updated}.
   * Outros eventos: vazio. Assinatura inválida: {@link InvalidWebhookException}.
   */
  Optional<String> accountUpdatedFromWebhook(String payload, String signatureHeader);

  class InvalidWebhookException extends RuntimeException {
    public InvalidWebhookException(String message) { super(message); }
  }
}
