package com.myboxydev.dev;

import com.myboxydev.dev.dto.ShippingOptionDTO;
import com.myboxydev.dev.service.MelhorEnvioClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MelhorEnvioClientTests {

  private static final String URL = "https://sandbox.melhorenvio.com.br/api/v2/me/shipment/calculate";
  private static final List<MelhorEnvioClient.Product> PRODUCTS = List.of(
          new MelhorEnvioClient.Product("p1", 8, 10, 8, new BigDecimal("0.200"), new BigDecimal("56.00"), 3));

  private RestTemplate restTemplate;
  private MockRestServiceServer server;

  @BeforeEach
  void setUp() {
    restTemplate = new RestTemplate();
    server = MockRestServiceServer.bindTo(restTemplate).build();
  }

  private MelhorEnvioClient client(String token, String services) {
    return new MelhorEnvioClient(restTemplate, "https://sandbox.melhorenvio.com.br/api/v2/", token,
            "MyBoxy (contato@myboxy.com.br)", services);
  }

  @Test
  void sendsProductsWithQuantityAndRequiredHeaders() {
    server.expect(requestTo(URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "Bearer abc"))
            .andExpect(header("User-Agent", "MyBoxy (contato@myboxy.com.br)"))
            .andExpect(header("Accept", MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.from.postal_code").value("01001000"))
            .andExpect(jsonPath("$.to.postal_code").value("11010000"))
            .andExpect(jsonPath("$.products[0].id").value("p1"))
            .andExpect(jsonPath("$.products[0].quantity").value(3))
            .andExpect(jsonPath("$.products[0].weight").value(0.2))
            .andExpect(jsonPath("$.products[0].insurance_value").value(56.0))
            .andExpect(jsonPath("$.services").doesNotExist())
            .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

    client("Bearer abc", "").calculate("01001000", "11010000", PRODUCTS);

    server.verify();
  }

  @Test
  void usesCustomPriceAndTimeSkipsErrorsAndSortsByPrice() {
    server.expect(requestTo(URL)).andRespond(withSuccess("""
            [
              {"id": 2, "name": "SEDEX", "price": "40.10", "custom_price": "38.50",
               "delivery_time": 2, "custom_delivery_time": 3, "company": {"id": 1, "name": "Correios"}},
              {"id": 1, "name": "PAC", "price": "22.00", "delivery_time": 7, "company": {"name": "Correios"}},
              {"id": 3, "name": ".Package", "error": "Serviço indisponível para o trecho.", "company": {"name": "Jadlog"}}
            ]""", MediaType.APPLICATION_JSON));

    List<ShippingOptionDTO> options = client("abc", "").calculate("01001000", "11010000", PRODUCTS);

    assertThat(options).extracting(ShippingOptionDTO::name).containsExactly("PAC", "SEDEX");
    assertThat(options.get(1).price()).isEqualByComparingTo("38.50");
    assertThat(options.get(1).deliveryDays()).isEqualTo(3);
    assertThat(options.get(0).id()).isEqualTo("1");
    assertThat(options.get(0).company()).isEqualTo("Correios");
  }

  @Test
  void sendsServicesFilterWhenConfigured() {
    server.expect(requestTo(URL))
            .andExpect(jsonPath("$.services").value("1,2"))
            .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

    client("abc", "1,2").calculate("01001000", "11010000", PRODUCTS);

    server.verify();
  }

  @Test
  void withoutTokenDoesNotCallAndIsUnavailable() {
    assertThatThrownBy(() -> client(" ", "").calculate("01001000", "11010000", PRODUCTS))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
    server.verify();
  }

  @Test
  void mapsMelhorEnvioErrors() {
    server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
    assertStatus(HttpStatus.SERVICE_UNAVAILABLE);

    server.reset();
    server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.valueOf(422))
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"message\":\"The given data was invalid.\",\"errors\":{\"to.postal_code\":[\"inválido\"]}}"));
    assertStatus(HttpStatus.BAD_REQUEST);

    server.reset();
    server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
    assertStatus(HttpStatus.BAD_GATEWAY);
  }

  private void assertStatus(HttpStatus expected) {
    assertThatThrownBy(() -> client("abc", "").calculate("01001000", "11010000", PRODUCTS))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    error -> assertThat(error.getStatusCode()).isEqualTo(expected));
  }
}
