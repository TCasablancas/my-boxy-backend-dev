package com.myboxydev.dev.service;

import com.myboxydev.dev.repository.CategoryRepository;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.repository.SubcategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ProductSuggestionService {
  public static final int DEFAULT_LIMIT = 8;
  public static final int MAX_LIMIT = 20;
  static final int MIN_QUERY_LENGTH = 2;

  private static final Locale PT_BR = Locale.of("pt", "BR");
  private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

  private final ProductRepository productRepository;
  private final SubcategoryRepository subcategoryRepository;
  private final CategoryRepository categoryRepository;

  @Transactional(readOnly = true)
  public List<String> suggest(String query, Integer limit) {
    String term = query == null ? "" : query.trim().toLowerCase(PT_BR);
    if (term.length() < MIN_QUERY_LENGTH) {
      return List.of();
    }
    int safeLimit = limit == null ? DEFAULT_LIMIT : Math.clamp(limit, 1, MAX_LIMIT);

    String escaped = escapeLike(term);
    String contains = "%" + escaped + "%";
    String prefix = escaped + "%";
    Limit dbLimit = Limit.of(safeLimit);

    List<String> candidates = new ArrayList<>();
    candidates.addAll(productRepository.findNameSuggestions(contains, prefix, dbLimit));
    candidates.addAll(subcategoryRepository.findNameSuggestions(contains, prefix, dbLimit));
    candidates.addAll(categoryRepository.findNameSuggestions(contains, prefix, dbLimit));

    Collator collator = Collator.getInstance(PT_BR);
    collator.setStrength(Collator.PRIMARY);
    String plainTerm = normalize(term);
    Comparator<String> order = Comparator
            .<String, Boolean>comparing(name -> !normalize(name).startsWith(plainTerm))
            .thenComparing(collator::compare);

    Map<String, String> unique = new LinkedHashMap<>();
    candidates.stream()
            .filter(Objects::nonNull)
            .map(String::trim)
            .filter(name -> !name.isEmpty())
            .sorted(order)
            .forEach(name -> unique.putIfAbsent(normalize(name), name));

    return unique.values().stream().limit(safeLimit).toList();
  }

  private static String normalize(String value) {
    String decomposed = Normalizer.normalize(value.toLowerCase(PT_BR), Normalizer.Form.NFD);
    return DIACRITICS.matcher(decomposed).replaceAll("");
  }

  // O termo vem do usuário: %, _ e o próprio caractere de escape não podem virar curinga
  private static String escapeLike(String term) {
    return term.replace("!", "!!").replace("%", "!%").replace("_", "!_");
  }
}
