package com.myboxydev.dev.support;

import java.text.Normalizer;
import java.util.regex.Pattern;

public final class H2Functions {
  private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

  private H2Functions() {
  }

  public static String unaccent(String value) {
    if (value == null) {
      return null;
    }
    return DIACRITICS.matcher(Normalizer.normalize(value, Normalizer.Form.NFD)).replaceAll("");
  }
}
