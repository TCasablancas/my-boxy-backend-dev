package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Checkout do carrinho: itens, endereço de entrega e serviço de frete escolhido. */
public record CheckoutRequestDTO(
        @NotNull(message = "Escolha o endereço de entrega")
        UUID addressId,


        @NotEmpty(message = "O carrinho está vazio")
        @Size(max = 50, message = "Até 50 produtos por pedido")
        List<@Valid CheckoutItem> items,

        @Schema(description = "Forma de entrega por loja (das opções de getCheckoutDeliveryOptions); loja ausente = opção padrão")
        List<@Valid DeliveryChoice> deliveries
) {
  public enum DeliveryType { CARRIER, HAND_DELIVERY, PICKUP, SELLER_DELIVERY }

  public record DeliveryChoice(
          @NotNull(message = "Loja inválida") UUID storeId,
          @NotNull(message = "Escolha a forma de entrega") DeliveryType type,
          @Schema(description = "Serviço do Melhor Envio (só CARRIER)", nullable = true) String shippingServiceId
  ) {}

  public record CheckoutItem(
          @NotNull(message = "Produto inválido") UUID productId,
          @NotNull @Min(value = 1, message = "Quantidade mínima 1") @Max(value = 99, message = "Quantidade máxima 99")
          Integer quantity
  ) {}
}
