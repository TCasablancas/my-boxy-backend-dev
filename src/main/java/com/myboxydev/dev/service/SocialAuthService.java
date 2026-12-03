package com.myboxydev.dev.service;

import com.myboxydev.dev.config.SupabaseProperties;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.domain.enums.SocialProvider;
import com.myboxydev.dev.dto.AuthResponseDTO;
import com.myboxydev.dev.dto.SocialAuthorizeResponseDTO;
import com.myboxydev.dev.dto.SocialExchangeRequestDTO;
import com.myboxydev.dev.exception.AuthRateLimitException;
import com.myboxydev.dev.repository.UserProfileRepository;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class SocialAuthService {
  static final String INVALID_PROVIDER = "Login social indisponível para este provedor.";
  static final String INVALID_CHALLENGE = "Código de verificação inválido.";
  static final String EXCHANGE_FAILED = "Não foi possível entrar com a rede social. Tente de novo.";
  static final String MISSING_EMAIL = "Sua conta da rede social não tem e-mail. Use outra forma de entrar.";
  private static final String CHALLENGE_PATTERN = "^[A-Za-z0-9_-]{43,128}$";
  private static final int FULL_NAME_MAX = 150;
  private static final int ALIAS_BASE_MAX = 24;

  private final UserProfileRepository userProfileRepository;
  private final UserService userService;
  private final TermsAcceptanceService termsAcceptanceService;
  private final RestTemplate restTemplate;
  private final SupabaseProperties supabaseProperties;

  public SocialAuthService(
          UserProfileRepository userProfileRepository,
          UserService userService,
          TermsAcceptanceService termsAcceptanceService,
          RestTemplate restTemplate,
          SupabaseProperties supabaseProperties
  ) {
    this.userProfileRepository = userProfileRepository;
    this.userService = userService;
    this.termsAcceptanceService = termsAcceptanceService;
    this.restTemplate = restTemplate;
    this.supabaseProperties = supabaseProperties;
  }

  public SocialAuthorizeResponseDTO authorize(String provider, String codeChallenge) {
    SocialProvider socialProvider = SocialProvider.from(provider)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_PROVIDER));
    if (codeChallenge == null || !codeChallenge.matches(CHALLENGE_PATTERN)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_CHALLENGE);
    }
    String url = UriComponentsBuilder.fromUriString(supabaseProperties.getAuthUrl() + "/authorize")
            .queryParam("provider", socialProvider.supabaseName())
            .queryParam("redirect_to", supabaseProperties.getSocialRedirectUrl())
            .queryParam("code_challenge", codeChallenge)
            .queryParam("code_challenge_method", "s256")
            .encode()
            .toUriString();
    return new SocialAuthorizeResponseDTO(url);
  }

  @Transactional
  public AuthResponseDTO exchange(SocialExchangeRequestDTO request) {
    SocialSession session = exchangeCode(request.authCode(), request.codeVerifier());
    UserProfileEntity profile = userProfileRepository.findById(session.userId())
            .orElseGet(() -> createMinimalProfile(session));
    if (request.termsVersion() != null && !request.termsVersion().isBlank()) {
      termsAcceptanceService.accept(profile.getId(), request.termsVersion());
    }
    return new AuthResponseDTO(
            session.accessToken(),
            session.refreshToken(),
            profile.getId(),
            profile.getEmail(),
            profile.getAlias(),
            profile.getFullName(),
            profile.getIsSeller()
    );
  }

  private UserProfileEntity createMinimalProfile(SocialSession session) {
    if (session.email() == null || session.email().isBlank()) {
      throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, MISSING_EMAIL);
    }
    String email = session.email().trim().toLowerCase(Locale.ROOT);
    String localPart = email.substring(0, Math.max(email.indexOf('@'), 0));
    String aliasBase = localPart.length() > ALIAS_BASE_MAX ? localPart.substring(0, ALIAS_BASE_MAX) : localPart;
    UserProfileEntity profile = UserProfileEntity.builder()
            .id(session.userId())
            .email(email)
            .fullName(fullName(session.fullName(), localPart))
            .alias(userService.generateSuggestedAlias(aliasBase))
            .hasCpfRegistered(false)
            .hasStoreRegistered(false)
            .isSeller(false)
            .build();
    return userProfileRepository.saveAndFlush(profile);
  }

  private String fullName(String metadataName, String fallback) {
    String name = metadataName == null || metadataName.isBlank() ? fallback : metadataName.trim();
    if (name.isBlank()) name = "Cliente MyBoxy";
    return name.length() > FULL_NAME_MAX ? name.substring(0, FULL_NAME_MAX) : name;
  }

  private SocialSession exchangeCode(String authCode, String codeVerifier) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set("apikey", supabaseProperties.getAnonKey());
    try {
      ResponseEntity<Map> response = restTemplate.postForEntity(
              supabaseProperties.getAuthUrl() + "/token?grant_type=pkce",
              new HttpEntity<>(Map.of("auth_code", authCode, "code_verifier", codeVerifier), headers),
              Map.class
      );
      return parseSession(response.getBody());
    } catch (RestClientResponseException exception) {
      if (exception.getStatusCode().value() == HttpStatus.TOO_MANY_REQUESTS.value()) {
        throw new AuthRateLimitException(AuthRateLimitException.REQUEST, null);
      }
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, EXCHANGE_FAILED);
    } catch (RestClientException exception) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Serviço de autenticação indisponível.");
    }
  }

  private SocialSession parseSession(Map<?, ?> body) {
    if (body == null || !(body.get("user") instanceof Map<?, ?> user)) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Resposta inválida do serviço de autenticação.");
    }
    try {
      Map<?, ?> metadata = user.get("user_metadata") instanceof Map<?, ?> map ? map : Map.of();
      Object name = metadata.get("full_name") != null ? metadata.get("full_name") : metadata.get("name");
      return new SocialSession(
              (String) body.get("access_token"),
              (String) body.get("refresh_token"),
              UUID.fromString((String) user.get("id")),
              (String) user.get("email"),
              name instanceof String value ? value : null
      );
    } catch (IllegalArgumentException | ClassCastException | NullPointerException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Resposta inválida do serviço de autenticação.");
    }
  }

  private record SocialSession(String accessToken, String refreshToken, UUID userId, String email, String fullName) {}
}
