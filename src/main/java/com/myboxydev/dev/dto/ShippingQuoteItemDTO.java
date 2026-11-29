package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Produto e quantidade a cotar. */
public record ShippingQuoteItemDTO(
  @NotNull UUID productId,
  @NotNull @Min(1) @Max(99)
  @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", maximum = "99")
  Integer quantity
) {}
