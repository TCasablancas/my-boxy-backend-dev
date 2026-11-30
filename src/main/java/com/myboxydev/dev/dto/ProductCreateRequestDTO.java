package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Produto novo na loja do vendedor logado. */
public record ProductCreateRequestDTO(
        @NotBlank(message = "Informe o nome do produto")
        @Size(max = 120, message = "O nome pode ter até 120 caracteres")
        String name,

        @Size(max = 4000, message = "A descrição pode ter até 4000 caracteres")
        String description,

        @NotNull(message = "Escolha a subcategoria")
        UUID subcategoryId,

        @NotNull(message = "Informe o preço")
        @DecimalMin(value = "0.01", message = "O preço deve ser maior que zero")
        @DecimalMax(value = "100000", message = "O preço pode ser até R$ 100.000")
        BigDecimal price,

        @Schema(description = "Desconto em % (0 a 90). O app converte desconto em reais para %.")
        @DecimalMin(value = "0", message = "O desconto não pode ser negativo")
        @DecimalMax(value = "90", message = "O desconto pode ser até 90%")
        BigDecimal discountPercentage,

        @Schema(description = "URLs devolvidas por POST /api/v1/me/seller/products/images, na ordem; a 1ª é a principal")
        @NotEmpty(message = "Envie ao menos uma foto")
        @Size(max = 8, message = "Envie até 8 fotos")
        List<@NotBlank String> imageUrls,

        @Schema(description = "Peso com embalagem, em gramas")
        @NotNull(message = "Informe o peso")
        @Min(value = 1, message = "Informe o peso")
        @Max(value = 30000, message = "O peso pode ser até 30 kg")
        Integer weightGrams,

        @NotNull(message = "Informe a largura") @Min(value = 1, message = "Informe a largura")
        @Max(value = 100, message = "A largura pode ser até 100 cm")
        Integer widthCm,

        @NotNull(message = "Informe a altura") @Min(value = 1, message = "Informe a altura")
        @Max(value = 100, message = "A altura pode ser até 100 cm")
        Integer heightCm,

        @NotNull(message = "Informe o comprimento") @Min(value = 1, message = "Informe o comprimento")
        @Max(value = 100, message = "O comprimento pode ser até 100 cm")
        Integer lengthCm,

        @NotNull(message = "Escolha pronta entrega ou sob encomenda")
        SaleType saleType,

        @Schema(description = "Dias para despachar. Obrigatório em MADE_TO_ORDER")
        @Min(value = 0, message = "O prazo não pode ser negativo")
        @Max(value = 60, message = "O prazo pode ser até 60 dias")
        Integer preparationDays,

        @Schema(description = "Peça única: o estoque vira 1")
        Boolean singlePiece,

        @Min(value = 0, message = "O estoque não pode ser negativo")
        @Max(value = 999, message = "O estoque pode ser até 999")
        Integer stockQuantity,

        @Schema(description = "Valor da entrega própria na sua região (vazio: sem entrega própria)")
        @DecimalMin(value = "0", message = "O valor da entrega não pode ser negativo")
        @DecimalMax(value = "1000", message = "O valor da entrega pode ser até R$ 1.000")
        BigDecimal localDeliveryPrice
) {
  public enum SaleType { READY_TO_SHIP, MADE_TO_ORDER }
}
