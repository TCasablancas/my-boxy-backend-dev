package com.myboxydev.dev.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Envio pela transportadora: rastreio obrigatório. */
public record ShipOrderRequestDTO(
        @NotBlank(message = "Informe o código de rastreio")
        @Pattern(regexp = "^[A-Za-z0-9\\- ]{4,40}$", message = "Código de rastreio inválido")
        String trackingCode
) {}
