package com.myboxydev.dev.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.myboxydev.dev.dto.ShippingOptionDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Chamadas HTTP ao Melhor Envio (API v2). Só transporte: monta headers, envia e traduz
 * resposta e erros. Regras de negócio (o que cotar) ficam no {@link MelhorEnvioService}.
 *
 * <p>Docs: https://docs.melhorenvio.com.br/reference/calculo-de-fretes-por-produtos
 */
@Component
public class MelhorEnvioClient {

  private static final Logger log = LoggerFactory.getLogger(MelhorEnvioClient.class);

  private final RestTemplate restTemplate;
  private final String apiUrl;
  private final String token;
  private final String userAgent;
  private final String services;

  public MelhorEnvioClient(
          RestTemplate restTemplate,
          @Value("${app.integrations.melhor-envio.api-url}") String apiUrl,
          @Value("${app.integrations.melhor-envio.token}") String token,
          @Value("${app.integrations.melhor-envio.user-agent}") String userAgent,
          @Value("${app.integrations.melhor-envio.services:}") String services
  ) {
    this.restTemplate = restTemplate;
    this.apiUrl = apiUrl.replaceAll("/+$", "");
    this.token = token == null ? "" : token.replaceFirst("^Bearer\\s+", "").trim();
    this.userAgent = userAgent;
    this.services = services == null ? "" : services.trim();
  }

  /** Um produto da cotação: medidas de 1 unidade, valor segurado de 1 unidade e quantidade. */
  public record Product(String id, int widthCm, int heightCm, int lengthCm, BigDecimal weightKg,
                        BigDecimal insuranceValue, int quantity) {}

  /**
   * POST /me/shipment/calculate em modo "produtos": o Melhor Envio monta as caixas.
   * Devolve só os serviços que podem entregar, do mais barato ao mais caro.
   */
  public List<ShippingOptionDTO> calculate(String fromPostalCode, String toPostalCode, List<Product> products) {
    if (token.isBlank()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Integração Melhor Envio não configurada");
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("from", Map.of("postal_code", fromPostalCode));
    body.put("to", Map.of("postal_code", toPostalCode));
    body.put("products", products.stream().map(product -> Map.of(
            "id", product.id(),
            "width", product.widthCm(),
            "height", product.heightCm(),
            "length", product.lengthCm(),
            "weight", product.weightKg(),
            "insurance_value", product.insuranceValue(),
            "quantity", product.quantity()
    )).toList());
    if (!services.isBlank()) body.put("services", services);

    try {
      ResponseEntity<Quote[]> response = restTemplate.exchange(
              apiUrl + "/me/shipment/calculate",
              HttpMethod.POST,
              new HttpEntity<>(body, headers()),
              Quote[].class
      );
      Quote[] quotes = response.getBody();
      if (!response.getStatusCode().is2xxSuccessful() || quotes == null) {
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Frete indisponível");
      }
      return Arrays.stream(quotes)
              .filter(quote -> quote.error() == null && quote.finalPrice() != null)
              .map(Quote::toOption)
              .sorted(Comparator.comparing(ShippingOptionDTO::price))
              .toList();
    } catch (HttpClientErrorException.Unauthorized exception) {
      log.error("[MelhorEnvio] token recusado (401): renovar MELHOR_ENVIO_TOKEN");
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Integração Melhor Envio sem autorização");
    } catch (HttpClientErrorException.UnprocessableContent exception) {
      log.warn("[MelhorEnvio] cotação recusada (422)");
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não foi possível cotar o frete para este CEP");
    } catch (HttpClientErrorException.TooManyRequests exception) {
      log.warn("[MelhorEnvio] limite de requisições atingido (429)");
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Frete temporariamente indisponível");
    } catch (RestClientException exception) {
      log.warn("[MelhorEnvio] falha na cotação: {}", exception.getClass().getSimpleName());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
              "Não foi possível consultar frete no Melhor Envio", exception);
    }
  }

  private HttpHeaders headers() {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.setAccept(List.of(MediaType.APPLICATION_JSON));
    headers.setBearerAuth(token);
    // Obrigatório no Melhor Envio: "Aplicação (email para contato técnico)"
    headers.set(HttpHeaders.USER_AGENT, userAgent);
    return headers;
  }

  /**
   * Item da resposta da cotação. {@code custom_*} já vem com as regras da conta (descontos,
   * prazo extra configurado no painel) e é o que deve ser mostrado; os outros são fallback.
   */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record Quote(
          String id,
          String name,
          Company company,
          BigDecimal price,
          @JsonProperty("custom_price") BigDecimal customPrice,
          @JsonProperty("delivery_time") Integer deliveryTime,
          @JsonProperty("custom_delivery_time") Integer customDeliveryTime,
          String error
  ) {
    BigDecimal finalPrice() {
      return customPrice != null ? customPrice : price;
    }

    ShippingOptionDTO toOption() {
      return new ShippingOptionDTO(
              id,
              name,
              company == null || company.name() == null ? "Transportadora" : company.name(),
              finalPrice(),
              customDeliveryTime != null ? customDeliveryTime : deliveryTime,
              null
      );
    }
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Company(String name) {}
}
