package com.myboxydev.dev.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.myboxydev.dev.dto.CheckoutRequestDTO.CheckoutItem;

import java.util.List;
import java.util.UUID;

/** Formas de entrega possíveis para os itens do carrinho, por loja. */
public record DeliveryOptionsRequestDTO(
        @NotNull(message = "Escolha o endereço de entrega") UUID addressId,
        @NotEmpty(message = "O carrinho está vazio") @Size(max = 50) List<@Valid CheckoutItem> items
) {}
