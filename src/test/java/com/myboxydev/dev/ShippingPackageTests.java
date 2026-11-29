package com.myboxydev.dev;

import com.myboxydev.dev.service.shipping.ShippingPackage;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ShippingPackageTests {

  @Test
  void twoSizesAreWidthAndLengthWithDefaultHeight() {
    ShippingPackage size = ShippingPackage.of("8x8cm", 200);

    assertThat(size.widthCm()).isEqualTo(8);
    assertThat(size.lengthCm()).isEqualTo(8);
    assertThat(size.heightCm()).isEqualTo(ShippingPackage.DEFAULT_HEIGHT_CM);
    assertThat(size.weightKg()).isEqualByComparingTo("0.2");
  }

  @Test
  void decimalCommaRoundsUp() {
    ShippingPackage size = ShippingPackage.of("4,6x6,5cm", 80);

    assertThat(size.widthCm()).isEqualTo(5);
    assertThat(size.lengthCm()).isEqualTo(7);
    assertThat(size.weightKg()).isEqualByComparingTo("0.08");
  }

  @Test
  void threeSizesAreWidthHeightLength() {
    ShippingPackage size = ShippingPackage.of("20 x 10 x 5 cm", 1500);

    assertThat(size.widthCm()).isEqualTo(20);
    assertThat(size.heightCm()).isEqualTo(10);
    assertThat(size.lengthCm()).isEqualTo(5);
    assertThat(size.weightKg()).isEqualByComparingTo("1.5");
  }

  @Test
  void missingDataUsesDefaults() {
    ShippingPackage size = ShippingPackage.of(null, null);

    assertThat(size.widthCm()).isEqualTo(ShippingPackage.DEFAULT_WIDTH_CM);
    assertThat(size.heightCm()).isEqualTo(ShippingPackage.DEFAULT_HEIGHT_CM);
    assertThat(size.lengthCm()).isEqualTo(ShippingPackage.DEFAULT_LENGTH_CM);
    assertThat(size.weightKg()).isEqualByComparingTo(ShippingPackage.DEFAULT_WEIGHT_KG);
    assertThat(ShippingPackage.of("sob medida", 0).weightKg()).isEqualByComparingTo(new BigDecimal("0.5"));
  }
}
