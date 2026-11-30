package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Entrega local da loja: em mãos, retirada e as cidades da região (além da cidade da loja). */
public record SellerDeliverySettingsDTO(
        @NotNull Boolean handDelivery,
        @NotNull Boolean pickup,
        @Schema(description = "Cidade da loja (sempre na região; só leitura)", nullable = true, accessMode = Schema.AccessMode.READ_ONLY)
        String storeCity,
        @NotNull @Size(max = 30, message = "Até 30 cidades")
        List<@Valid RegionCity> cities
) {
  public record RegionCity(
          @NotBlank(message = "Informe a cidade") @Size(max = 100) String city,
          @NotBlank @Pattern(regexp = "^[A-Za-z]{2}$", message = "UF com 2 letras") String state
  ) {}
}
