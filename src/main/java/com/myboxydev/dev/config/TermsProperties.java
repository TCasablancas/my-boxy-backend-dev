package com.myboxydev.dev.config;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.terms")
public class TermsProperties {

  @NotBlank(message = "TERMS_CURRENT_VERSION deve ser configurada")
  private String currentVersion;
}
