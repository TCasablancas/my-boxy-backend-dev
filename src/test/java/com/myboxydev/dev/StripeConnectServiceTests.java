package com.myboxydev.dev;

import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.StripeConnectStatusDTO;
import com.myboxydev.dev.dto.StripeLinkDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.service.stripe.StripeConnectGateway;
import com.myboxydev.dev.service.stripe.StripeConnectGateway.AccountPrefill;
import com.myboxydev.dev.service.stripe.StripeConnectGateway.AccountSnapshot;
import com.myboxydev.dev.service.stripe.StripeConnectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StripeConnectServiceTests {

  private SellerProfileRepository repository;
  private StripeConnectGateway gateway;
  private StripeConnectService service;
  private final UUID userId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    repository = mock(SellerProfileRepository.class);
    gateway = mock(StripeConnectGateway.class);
    service = new StripeConnectService(repository, gateway, "https://bff.test/");
  }

  private SellerProfileEntity seller(String accountId) {
    UserProfileEntity user = new UserProfileEntity();
    user.setFullName("Ana Maria Souza");
    user.setEmail("ana@myboxy.test");
    SellerProfileEntity seller = new SellerProfileEntity();
    seller.setId(UUID.randomUUID());
    seller.setUserProfile(user);
    seller.setStripeAccountId(accountId);
    seller.setStripeOnboardingCompleted(false);
    when(repository.findByUserProfileId(userId)).thenReturn(Optional.of(seller));
    return seller;
  }

  private static AccountSnapshot account(boolean submitted, boolean payouts, String transfers,
                                         List<String> due, String disabled) {
    return new AccountSnapshot("acct_1", submitted, payouts, transfers, due, List.of(), disabled);
  }

  @Test
  void firstOnboardingCreatesAccountWithPrefillAndSavesIt() {
    SellerProfileEntity seller = seller(null);
    when(gateway.createAccount(any(), anyString())).thenReturn("acct_new");
    when(gateway.createOnboardingLink(anyString(), anyString(), anyString()))
            .thenReturn(new StripeConnectGateway.OnboardingLink("https://connect.stripe.com/x", Instant.EPOCH));

    StripeLinkDTO link = service.onboardingLink(userId);

    ArgumentCaptor<AccountPrefill> prefill = ArgumentCaptor.forClass(AccountPrefill.class);
    verify(gateway).createAccount(prefill.capture(), eq("connect-account-" + seller.getId()));
    assertThat(prefill.getValue().email()).isEqualTo("ana@myboxy.test");
    assertThat(prefill.getValue().firstName()).isEqualTo("Ana");
    assertThat(prefill.getValue().lastName()).isEqualTo("Maria Souza");
    assertThat(seller.getStripeAccountId()).isEqualTo("acct_new");
    verify(repository).save(seller);
    verify(gateway).createOnboardingLink("acct_new",
            "https://bff.test/stripe/connect/refresh", "https://bff.test/stripe/connect/return");
    assertThat(link.url()).isEqualTo("https://connect.stripe.com/x");
  }

  @Test
  void existingAccountOnlyGetsNewLink() {
    seller("acct_old");
    when(gateway.createOnboardingLink(anyString(), anyString(), anyString()))
            .thenReturn(new StripeConnectGateway.OnboardingLink("https://connect.stripe.com/y", Instant.EPOCH));

    service.onboardingLink(userId);

    verify(gateway, never()).createAccount(any(), anyString());
    verify(gateway).createOnboardingLink(eq("acct_old"), anyString(), anyString());
  }

  @Test
  void withoutStoreOnboardingIsConflictAndStatusIsNoStore() {
    when(repository.findByUserProfileId(userId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.onboardingLink(userId)).isInstanceOf(BusinessRuleException.class);
    assertThat(service.status(userId).status()).isEqualTo("NO_STORE");
    verifyNoInteractions(gateway);
  }

  @Test
  void statusWithoutAccountIsNotStarted() {
    seller(null);

    assertThat(service.status(userId).status()).isEqualTo("NOT_STARTED");
    verifyNoInteractions(gateway);
  }

  @Test
  void activeAccountMarksOnboardingCompleted() {
    SellerProfileEntity seller = seller("acct_1");
    when(gateway.retrieveAccount("acct_1")).thenReturn(account(true, true, "active", List.of(), null));

    StripeConnectStatusDTO status = service.status(userId);

    assertThat(status.status()).isEqualTo("ACTIVE");
    assertThat(status.transfersActive()).isTrue();
    assertThat(seller.getStripeOnboardingCompleted()).isTrue();
    verify(repository).save(seller);
  }

  @Test
  void statusMapping() {
    assertThat(map(account(false, false, "inactive", List.of("individual.id_number"), "requirements.past_due")))
            .isEqualTo("PENDING");
    assertThat(map(account(true, false, "inactive", List.of("individual.verification.document"), null)))
            .isEqualTo("ACTION_REQUIRED");
    assertThat(map(account(true, false, "pending", List.of(), "requirements.pending_verification")))
            .isEqualTo("IN_REVIEW");
    assertThat(map(account(true, false, "inactive", List.of(), "rejected.fraud"))).isEqualTo("REJECTED");
    assertThat(map(account(true, true, "active", List.of(), null))).isEqualTo("ACTIVE");
  }

  private String map(AccountSnapshot account) {
    seller("acct_1");
    when(gateway.retrieveAccount("acct_1")).thenReturn(account);
    return service.status(userId).status();
  }

  @Test
  void dashboardNeedsSubmittedDetails() {
    seller("acct_1");
    when(gateway.retrieveAccount("acct_1")).thenReturn(account(false, false, "inactive", List.of("x"), null));

    assertThatThrownBy(() -> service.dashboardLink(userId)).isInstanceOf(BusinessRuleException.class);

    when(gateway.retrieveAccount("acct_1")).thenReturn(account(true, true, "active", List.of(), null));
    when(gateway.createDashboardLink("acct_1")).thenReturn("https://connect.stripe.com/express/abc");
    assertThat(service.dashboardLink(userId).url()).isEqualTo("https://connect.stripe.com/express/abc");
  }

  @Test
  void webhookRereadsAccountAndUpdatesSeller() {
    SellerProfileEntity seller = new SellerProfileEntity();
    seller.setStripeOnboardingCompleted(false);
    when(gateway.accountUpdatedFromWebhook("{}", "sig")).thenReturn(Optional.of("acct_9"));
    when(repository.findByStripeAccountId("acct_9")).thenReturn(Optional.of(seller));
    when(gateway.retrieveAccount("acct_9")).thenReturn(account(true, true, "active", List.of(), null));

    service.handleWebhook("{}", "sig");

    assertThat(seller.getStripeOnboardingCompleted()).isTrue();
  }

  @Test
  void otherWebhookEventsAreIgnored() {
    when(gateway.accountUpdatedFromWebhook("{}", "sig")).thenReturn(Optional.empty());

    service.handleWebhook("{}", "sig");

    verifyNoInteractions(repository);
  }
}
