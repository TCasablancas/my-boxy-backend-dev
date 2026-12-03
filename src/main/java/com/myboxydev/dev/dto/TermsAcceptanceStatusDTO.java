package com.myboxydev.dev.dto;

import java.time.OffsetDateTime;

public record TermsAcceptanceStatusDTO(
  String currentVersion,
  boolean accepted,
  OffsetDateTime acceptedAt
) {}
