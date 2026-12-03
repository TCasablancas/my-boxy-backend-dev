package com.myboxydev.dev.domain.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

public enum SocialProvider {
  GOOGLE,
  APPLE,
  FACEBOOK;

  public String supabaseName() {
    return name().toLowerCase(Locale.ROOT);
  }

  public static Optional<SocialProvider> from(String value) {
    if (value == null) return Optional.empty();
    String normalized = value.trim().toUpperCase(Locale.ROOT);
    return Arrays.stream(values()).filter(provider -> provider.name().equals(normalized)).findFirst();
  }
}
