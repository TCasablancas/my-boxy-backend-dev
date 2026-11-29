package com.myboxydev.dev;

import com.myboxydev.dev.dto.ShippingOptionDTO;
import com.myboxydev.dev.dto.ShippingQuoteItemDTO;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.service.MelhorEnvioClient;
import com.myboxydev.dev.service.MelhorEnvioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MelhorEnvioServiceTests {

  private ProductRepository productRepository;
  private MelhorEnvioClient client;
  private MelhorEnvioService service;

  @BeforeEach
  void setUp() {
    productRepository = mock(ProductRepository.class);
    client = mock(MelhorEnvioClient.class);
    service = new MelhorEnvioService(productRepository, client, "01001-000");
  }

  private static ProductModel product(UUID id, String price, Integer grams, String dimensions) {
    ProductModel product = new ProductModel();
    product.setId(id);
    product.setPrice(new BigDecimal(price));
    product.setWeight(grams);
    product.setDimensions(dimensions);
    return product;
  }

  @SuppressWarnings("unchecked")
  @Test
  void quotesAllItemsTogetherWithRealSizesAndQuantity() {
    UUID candle = UUID.randomUUID();
    UUID mug = UUID.randomUUID();
    when(productRepository.findAllById(any())).thenReturn(List.of(
            product(candle, "56.00", 200, "8x8cm"),
            product(mug, "90.00", null, null)));
    List<ShippingOptionDTO> options = List.of(
            new ShippingOptionDTO("1", "PAC", "Correios", new BigDecimal("25.00"), 7, null));
    when(client.calculate(anyString(), anyString(), anyList())).thenReturn(options);

    List<ShippingOptionDTO> result = service.quote(List.of(
            new ShippingQuoteItemDTO(candle, 2),
            new ShippingQuoteItemDTO(mug, 1),
            new ShippingQuoteItemDTO(candle, 1)), "11010-000");

    ArgumentCaptor<List<MelhorEnvioClient.Product>> sent = ArgumentCaptor.forClass(List.class);
    verify(client).calculate(eq("01001000"), eq("11010000"), sent.capture());
    assertThat(result).isEqualTo(options);
    assertThat(sent.getValue()).hasSize(2);
    MelhorEnvioClient.Product first = sent.getValue().get(0);
    assertThat(first.id()).isEqualTo(candle.toString());
    assertThat(first.quantity()).isEqualTo(3);
    assertThat(first.widthCm()).isEqualTo(8);
    assertThat(first.weightKg()).isEqualByComparingTo("0.2");
    assertThat(first.insuranceValue()).isEqualByComparingTo("56.00");
    assertThat(sent.getValue().get(1).weightKg()).isEqualByComparingTo("0.5");
  }

  @Test
  void unknownProductIs404() {
    when(productRepository.findAllById(any())).thenReturn(List.of());

    assertThatThrownBy(() -> service.quote(List.of(new ShippingQuoteItemDTO(UUID.randomUUID(), 1)), "11010000"))
            .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void invalidInputIs400WithoutCallingMelhorEnvio() {
    UUID id = UUID.randomUUID();
    assertBadRequest(() -> service.quote(List.of(new ShippingQuoteItemDTO(id, 1)), "123"));
    assertBadRequest(() -> service.quote(List.of(), "11010000"));
    assertBadRequest(() -> service.quote(List.of(new ShippingQuoteItemDTO(id, 60), new ShippingQuoteItemDTO(id, 60)), "11010000"));
    verifyNoInteractions(client);
  }

  @Test
  void cheapestCostUsesQuantity() {
    UUID id = UUID.randomUUID();
    when(productRepository.findAllById(any())).thenReturn(List.of(product(id, "10.00", 100, null)));
    when(client.calculate(anyString(), anyString(), anyList())).thenReturn(List.of(
            new ShippingOptionDTO("2", "SEDEX", "Correios", new BigDecimal("40.00"), 2, null),
            new ShippingOptionDTO("1", "PAC", "Correios", new BigDecimal("21.00"), 6, null)));

    BigDecimal cost = service.calculateShippingCost(id, 4, "11010000");

    assertThat(cost).isEqualByComparingTo("21.00");
  }

  @Test
  void noOptionIsUnavailable() {
    UUID id = UUID.randomUUID();
    when(productRepository.findAllById(any())).thenReturn(List.of(product(id, "10.00", 100, null)));
    when(client.calculate(anyString(), anyString(), anyList())).thenReturn(List.of());

    assertThatThrownBy(() -> service.calculateShippingCost(id, 1, "11010000"))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
  }

  private static void assertBadRequest(Runnable call) {
    assertThatThrownBy(call::run)
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
  }
}
