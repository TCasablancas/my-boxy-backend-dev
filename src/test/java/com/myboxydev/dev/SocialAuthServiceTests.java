package com.myboxydev.dev;

import com.myboxydev.dev.config.SupabaseProperties;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.AuthResponseDTO;
import com.myboxydev.dev.dto.SocialAuthorizeResponseDTO;
import com.myboxydev.dev.dto.SocialExchangeRequestDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.service.SocialAuthService;
import com.myboxydev.dev.service.TermsAcceptanceService;
import com.myboxydev.dev.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SocialAuthServiceTests {
  private static final String TOKEN_URL = "https://example.test/auth/v1/token?grant_type=pkce";
  private static final String VERIFIER = "v".repeat(64);
  private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";
  private static final UUID USER_ID = UUID.randomUUID();

  private MockRestServiceServer server;
  private UserProfileRepository userProfileRepository;
  private UserService userService;
  private TermsAcceptanceService termsAcceptanceService;
  private SocialAuthService service;

  @BeforeEach
  void setUp() {
    RestTemplate restTemplate = new RestTemplate();
    server = MockRestServiceServer.bindTo(restTemplate).build();
    userProfileRepository = mock(UserProfileRepository.class);
    userService = mock(UserService.class);
    termsAcceptanceService = mock(TermsAcceptanceService.class);
    SupabaseProperties properties = new SupabaseProperties();
    properties.setAuthUrl("https://example.test/auth/v1");
    properties.setAnonKey("anon");
    properties.setServiceRoleKey("service");
    properties.setSocialRedirectUrl("com.myboxy.app://login-callback");
    service = new SocialAuthService(userProfileRepository, userService, termsAcceptanceService, restTemplate, properties);
    when(userProfileRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
  }

  private void tokenResponds(String userJson) {
    server.expect(requestTo(TOKEN_URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("apikey", "anon"))
            .andExpect(content().json("{\"auth_code\":\"code-1\",\"code_verifier\":\"" + VERIFIER + "\"}"))
            .andRespond(withSuccess(
                    "{\"access_token\":\"a\",\"refresh_token\":\"r\",\"user\":" + userJson + "}",
                    MediaType.APPLICATION_JSON));
  }

  private String user(String email, String fullName) {
    String metadata = fullName == null ? "{}" : "{\"full_name\":\"" + fullName + "\"}";
    String emailJson = email == null ? "null" : "\"" + email + "\"";
    return "{\"id\":\"" + USER_ID + "\",\"email\":" + emailJson + ",\"user_metadata\":" + metadata + "}";
  }

  @Test
  void authorizeBuildsSupabaseUrl() {
    SocialAuthorizeResponseDTO response = service.authorize("Google", CHALLENGE);

    assertThat(response.url()).isEqualTo("https://example.test/auth/v1/authorize?provider=google"
            + "&redirect_to=com.myboxy.app://login-callback&code_challenge=" + CHALLENGE
            + "&code_challenge_method=s256");
  }

  @Test
  void authorizeRejectsUnknownProvider() {
    assertThatThrownBy(() -> service.authorize("github", CHALLENGE))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
  }

  @Test
  void authorizeRejectsInvalidChallenge() {
    assertThatThrownBy(() -> service.authorize("apple", "curto"))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
  }

  @Test
  void firstAccessCreatesMinimalProfile() {
    tokenResponds(user("Ana.Souza@Gmail.com", "Ana Souza"));
    when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.empty());
    when(userService.generateSuggestedAlias("ana.souza")).thenReturn("ana.souza1");

    AuthResponseDTO response = service.exchange(new SocialExchangeRequestDTO("code-1", VERIFIER, "2026-12-02"));

    ArgumentCaptor<UserProfileEntity> saved = ArgumentCaptor.forClass(UserProfileEntity.class);
    verify(userProfileRepository).saveAndFlush(saved.capture());
    assertThat(saved.getValue().getEmail()).isEqualTo("ana.souza@gmail.com");
    assertThat(saved.getValue().getFullName()).isEqualTo("Ana Souza");
    assertThat(saved.getValue().getAlias()).isEqualTo("ana.souza1");
    assertThat(saved.getValue().getCpfHash()).isNull();
    assertThat(saved.getValue().getHasCpfRegistered()).isFalse();
    assertThat(response.accessToken()).isEqualTo("a");
    assertThat(response.refreshToken()).isEqualTo("r");
    assertThat(response.alias()).isEqualTo("ana.souza1");
    verify(termsAcceptanceService).accept(USER_ID, "2026-12-02");
  }

  @Test
  void nameFallsBackToEmailWhenProviderSendsNone() {
    tokenResponds(user("bia@icloud.com", null));
    when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.empty());
    when(userService.generateSuggestedAlias(anyString())).thenReturn("bia");

    AuthResponseDTO response = service.exchange(new SocialExchangeRequestDTO("code-1", VERIFIER, null));

    assertThat(response.fullName()).isEqualTo("bia");
    verify(termsAcceptanceService, never()).accept(any(), any());
  }

  @Test
  void existingProfileIsKept() {
    tokenResponds(user("ana@gmail.com", "Outro Nome"));
    when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.of(UserProfileEntity.builder()
            .id(USER_ID).email("ana@gmail.com").alias("ana").fullName("Ana Souza").isSeller(true).build()));

    AuthResponseDTO response = service.exchange(new SocialExchangeRequestDTO("code-1", VERIFIER, null));

    verify(userProfileRepository, never()).saveAndFlush(any());
    assertThat(response.fullName()).isEqualTo("Ana Souza");
    assertThat(response.isSeller()).isTrue();
  }

  @Test
  void missingEmailIs422() {
    tokenResponds(user(null, "Sem Email"));
    when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.exchange(new SocialExchangeRequestDTO("code-1", VERIFIER, null)))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode().value()).isEqualTo(422));
    verify(userProfileRepository, never()).saveAndFlush(any());
  }

  @Test
  void rejectedCodeIs401() {
    server.expect(requestTo(TOKEN_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"error_code\":\"flow_state_not_found\"}"));

    assertThatThrownBy(() -> service.exchange(new SocialExchangeRequestDTO("code-1", VERIFIER, null)))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode().value()).isEqualTo(401));
  }

  @Test
  void outdatedTermsPropagate() {
    tokenResponds(user("ana@gmail.com", "Ana"));
    when(userProfileRepository.findById(USER_ID)).thenReturn(Optional.of(UserProfileEntity.builder()
            .id(USER_ID).email("ana@gmail.com").alias("ana").fullName("Ana").isSeller(false).build()));
    doThrow(new BusinessRuleException("Versão dos termos desatualizada"))
            .when(termsAcceptanceService).accept(USER_ID, "2020-01-01");

    assertThatThrownBy(() -> service.exchange(new SocialExchangeRequestDTO("code-1", VERIFIER, "2020-01-01")))
            .isInstanceOf(BusinessRuleException.class);
  }
}
