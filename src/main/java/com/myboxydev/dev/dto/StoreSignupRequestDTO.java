package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Cadastro da loja do usuário logado (formulário "Criar loja" do app). */
public record StoreSignupRequestDTO(
        @Schema(description = "Nome da loja", example = "Ateliê Barro Vivo")
        @NotBlank(message = "Informe o nome da loja")
        @Size(max = 100, message = "O nome da loja pode ter até 100 caracteres")
        String name,

        @Schema(description = "Endereço da loja no app (vira o slug). Aceita @, acentos e espaços; o BFF normaliza.",
                example = "barro-vivo")
        @NotBlank(message = "Informe o endereço da loja")
        @Size(max = 60, message = "O endereço da loja é longo demais")
        String handle,

        @Schema(description = "Sobre a loja")
        @Size(max = 1000, message = "A descrição pode ter até 1000 caracteres")
        String bio,

        @NotNull(message = "Informe quem é dono da loja")
        OwnershipType ownershipType,

        @NotNull(message = "Informe a origem dos produtos")
        CurationType curationType,

        @NotEmpty(message = "Escolha ao menos uma forma de entrega")
        List<DeliveryType> deliveryTypes,

        @Schema(description = "Prazo de devolução: 7, 15 ou 30 dias. Padrão 7.", example = "7")
        Integer returnPeriodDays,

        @Size(max = 2000, message = "Os cuidados podem ter até 2000 caracteres")
        String careInstructions,

        @NotNull(message = "Aceite os termos de curadoria")
        @AssertTrue(message = "Aceite os termos de curadoria")
        Boolean acceptedCurationTerms
) {
  public enum OwnershipType { SOLE_OWNER, PARTNER }

  public enum CurationType { SELF_MADE, PARTNER_PRODUCTION, PARTNER_RESALE, CRAFT_SUPPLIES }

  public enum DeliveryType { CARRIER_SHIPPING, HAND_DELIVERY, PICKUP }
}
