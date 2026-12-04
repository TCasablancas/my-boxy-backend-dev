package com.myboxydev.dev.dto;

import com.myboxydev.dev.domain.enums.SearchSuggestionType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

public record SearchSuggestionDTO(
  String label,
  SearchSuggestionType type,

  @Schema(nullable = true)
  UUID id
) {}
