package com.myboxydev.dev.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Cotação do pedido: CEP de destino e os itens (até 50 produtos distintos). */
public record ShippingQuoteRequestDTO(
  @NotBlank String postalCode,
  @NotEmpty @Size(max = 50) List<@Valid ShippingQuoteItemDTO> items
) {}
