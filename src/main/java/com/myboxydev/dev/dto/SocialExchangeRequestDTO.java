package com.myboxydev.dev.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SocialExchangeRequestDTO(
  @JsonProperty("auth_code")
  @NotBlank
  @Size(max = 512)
  String authCode,

  @JsonProperty("code_verifier")
  @NotBlank
  @Pattern(regexp = "^[A-Za-z0-9._~-]{43,128}$")
  String codeVerifier,

  @JsonProperty("terms_version")
  @Size(max = 20)
  String termsVersion
) {}
