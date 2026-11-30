package com.myboxydev.dev.service.stripe;

import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.StripeConnectStatusDTO;
import com.myboxydev.dev.dto.StripeLinkDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.service.stripe.StripeConnectGateway.AccountPrefill;
import com.myboxydev.dev.service.stripe.StripeConnectGateway.AccountSnapshot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Onboarding do vendedor no Stripe Connect: cria a conta conectada na primeira vez, gera o
 * link do cadastro hospedado pela Stripe e acompanha a situação (API + webhook
 * {@code account.updated}). A conta fica em {@code seller_profiles.stripe_account_id}.
 */
@Service
public class StripeConnectService {

  private static final Logger log = LoggerFactory.getLogger(StripeConnectService.class);

  private final SellerProfileRepository sellerProfileRepository;
  private final StripeConnectGateway gateway;
  private final String publicUrl;

  public StripeConnectService(
          SellerProfileRepository sellerProfileRepository,
          StripeConnectGateway gateway,
          @Value("${app.public-url}") String publicUrl
  ) {
    this.sellerProfileRepository = sellerProfileRepository;
    this.gateway = gateway;
    this.publicUrl = publicUrl.replaceAll("/+$", "");
  }

  /** Link do cadastro na Stripe. Cria a conta conectada se o vendedor ainda não tiver. */
  @Transactional
  public StripeLinkDTO onboardingLink(UUID userId) {
    SellerProfileEntity seller = requireSeller(userId);
    String accountId = seller.getStripeAccountId();
    if (accountId == null || accountId.isBlank()) {
      accountId = gateway.createAccount(prefill(seller, userId), "connect-account-" + seller.getId());
      seller.setStripeAccountId(accountId);
      seller.setStripeOnboardingCompleted(false);
      sellerProfileRepository.save(seller);
      log.info("[StripeConnect] conta conectada criada para o vendedor {}", seller.getId());
    }
    StripeConnectGateway.OnboardingLink link = gateway.createOnboardingLink(
            accountId, publicUrl + "/stripe/connect/refresh", publicUrl + "/stripe/connect/return");
    return new StripeLinkDTO(link.url(), link.expiresAt());
  }

  /** Situação atual, lida da Stripe (e gravada em stripe_onboarding_completed). */
  @Transactional
  public StripeConnectStatusDTO status(UUID userId) {
    Optional<SellerProfileEntity> seller = sellerProfileRepository.findByUserProfileId(userId);
    if (seller.isEmpty()) return new StripeConnectStatusDTO("NO_STORE", false, false, false, 0);
    String accountId = seller.get().getStripeAccountId();
    if (accountId == null || accountId.isBlank()) {
      return new StripeConnectStatusDTO("NOT_STARTED", false, false, false, 0);
    }
    AccountSnapshot account = gateway.retrieveAccount(accountId);
    syncCompleted(seller.get(), account);
    return toStatus(account);
  }

  /** Link do painel Express (repasses e dados bancários). Só depois de enviar o cadastro. */
  @Transactional(readOnly = true)
  public StripeLinkDTO dashboardLink(UUID userId) {
    SellerProfileEntity seller = requireSeller(userId);
    String accountId = seller.getStripeAccountId();
    if (accountId == null || accountId.isBlank() || !gateway.retrieveAccount(accountId).detailsSubmitted()) {
      throw new BusinessRuleException("Conclua o cadastro de recebimentos antes de abrir o painel");
    }
    return new StripeLinkDTO(gateway.createDashboardLink(accountId), null);
  }

  /** Webhook do Connect. Relê a conta na API (fonte da verdade) e atualiza o vendedor. */
  @Transactional
  public void handleWebhook(String payload, String signatureHeader) {
    Optional<String> accountId = gateway.accountUpdatedFromWebhook(payload, signatureHeader);
    if (accountId.isEmpty()) return;
    sellerProfileRepository.findByStripeAccountId(accountId.get()).ifPresentOrElse(
            seller -> syncCompleted(seller, gateway.retrieveAccount(accountId.get())),
            () -> log.warn("[StripeConnect] account.updated de conta sem vendedor: {}", accountId.get()));
  }

  static StripeConnectStatusDTO toStatus(AccountSnapshot account) {
    boolean transfersActive = "active".equals(account.transfersCapability());
    int pending = account.currentlyDue().size() + account.pastDue().size();
    String status;
    if (account.disabledReason() != null && account.disabledReason().startsWith("rejected")) {
      status = "REJECTED";
    } else if (!account.detailsSubmitted()) {
      status = "PENDING";
    } else if (pending > 0) {
      status = "ACTION_REQUIRED";
    } else if (transfersActive && account.payoutsEnabled()) {
      status = "ACTIVE";
    } else {
      status = "IN_REVIEW";
    }
    return new StripeConnectStatusDTO(status, account.detailsSubmitted(), account.payoutsEnabled(), transfersActive, pending);
  }

  private void syncCompleted(SellerProfileEntity seller, AccountSnapshot account) {
    boolean completed = "ACTIVE".equals(toStatus(account).status());
    if (!Boolean.valueOf(completed).equals(seller.getStripeOnboardingCompleted())) {
      seller.setStripeOnboardingCompleted(completed);
      sellerProfileRepository.save(seller);
    }
  }

  private SellerProfileEntity requireSeller(UUID userId) {
    return sellerProfileRepository.findByUserProfileId(userId)
            .orElseThrow(() -> new BusinessRuleException("Cadastre sua loja antes de ativar os recebimentos"));
  }

  private static AccountPrefill prefill(SellerProfileEntity seller, UUID userId) {
    UserProfileEntity user = seller.getUserProfile();
    String fullName = user == null || user.getFullName() == null ? "" : user.getFullName().trim();
    int space = fullName.indexOf(' ');
    String firstName = fullName.isEmpty() ? null : space < 0 ? fullName : fullName.substring(0, space);
    String lastName = space < 0 ? null : fullName.substring(space + 1).trim();
    return new AccountPrefill(user == null ? null : user.getEmail(), firstName, lastName,
            seller.getId().toString(), userId.toString());
  }
}
