package com.myboxydev.dev.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Código que o comprador mostra na entrega em mãos/retirada. */
public record HandshakeRequestDTO(
        @NotBlank(message = "Informe o código do comprador")
        @Pattern(regexp = "^\\d{6}$", message = "O código tem 6 números")
        String code
) {}
