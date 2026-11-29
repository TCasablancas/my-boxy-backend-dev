package com.myboxydev.dev.service.shipping;

import com.myboxydev.dev.model.ProductModel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Medidas de envio de UMA unidade do produto, no formato do Melhor Envio
 * (centímetros inteiros e quilos).
 *
 * <p>O cadastro guarda peso em gramas ({@code products.weight}) e medidas em texto livre
 * ({@code products.dimensions}, ex.: "8x8cm", "4,6x6,5cm", "20 x 10 x 5 cm"). O que faltar
 * usa os padrões abaixo, os mesmos que a cotação usava antes.
 */
public record ShippingPackage(int widthCm, int heightCm, int lengthCm, BigDecimal weightKg) {

  public static final int DEFAULT_WIDTH_CM = 15;
  public static final int DEFAULT_HEIGHT_CM = 10;
  public static final int DEFAULT_LENGTH_CM = 20;
  public static final BigDecimal DEFAULT_WEIGHT_KG = new BigDecimal("0.50");

  private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)?");

  public static ShippingPackage of(ProductModel product) {
    return of(product.getDimensions(), product.getWeight());
  }

  /**
   * @param dimensions texto livre com 2 ou 3 medidas em cm. Com 3: largura x altura x comprimento.
   *                   Com 2: largura x comprimento (altura padrão).
   * @param weightGrams peso em gramas; nulo ou zero usa o padrão.
   */
  public static ShippingPackage of(String dimensions, Integer weightGrams) {
    List<Integer> sizes = parseSizes(dimensions);
    int width = DEFAULT_WIDTH_CM;
    int height = DEFAULT_HEIGHT_CM;
    int length = DEFAULT_LENGTH_CM;
    if (sizes.size() >= 3) {
      width = sizes.get(0);
      height = sizes.get(1);
      length = sizes.get(2);
    } else if (sizes.size() == 2) {
      width = sizes.get(0);
      length = sizes.get(1);
    }
    BigDecimal weight = weightGrams == null || weightGrams <= 0
            ? DEFAULT_WEIGHT_KG
            : BigDecimal.valueOf(weightGrams).divide(BigDecimal.valueOf(1000), 3, RoundingMode.HALF_UP);
    return new ShippingPackage(width, height, length, weight);
  }

  /** Números do texto, arredondados para cima (o Melhor Envio só aceita cm inteiros). */
  private static List<Integer> parseSizes(String dimensions) {
    List<Integer> sizes = new ArrayList<>();
    if (dimensions == null) return sizes;
    Matcher matcher = NUMBER.matcher(dimensions);
    while (matcher.find() && sizes.size() < 3) {
      BigDecimal value = new BigDecimal(matcher.group().replace(',', '.'));
      if (value.signum() <= 0) continue;
      sizes.add(value.setScale(0, RoundingMode.CEILING).intValueExact());
    }
    return sizes;
  }
}
