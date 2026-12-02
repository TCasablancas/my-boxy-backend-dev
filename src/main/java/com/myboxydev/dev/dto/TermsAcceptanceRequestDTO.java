package com.myboxydev.dev.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TermsAcceptanceRequestDTO(
  @NotBlank
  @Size(max = 20)
  String termsVersion
) {}
