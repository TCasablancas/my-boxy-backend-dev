package com.myboxydev.dev.service;

import com.myboxydev.dev.dto.ShippingOptionDTO;
import com.myboxydev.dev.dto.ShippingQuoteItemDTO;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.service.shipping.ShippingPackage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Frete pelo Melhor Envio. Converte produtos do catálogo em pacotes (peso e medidas reais)
 * e cota tudo numa chamada só, com a quantidade de cada item.
 *
 * <p>Origem: cada loja despacha do próprio CEP ({@code stores.origin_postal_code}); loja sem
 * CEP usa {@code MELHOR_ENVIO_ORIGIN_POSTAL_CODE}. Pedido com lojas de CEPs diferentes vira uma
 * cotação por origem, e as opções são somadas por serviço (ver {@link #combine}).
 */
@Service
public class MelhorEnvioService {

  /** Mesmo limite do carrinho. */
  static final int MAX_QUANTITY = 99;

  private final ProductRepository productRepository;
  private final MelhorEnvioClient client;
  private final String defaultOriginPostalCode;

  public MelhorEnvioService(
          ProductRepository productRepository,
          MelhorEnvioClient client,
          @Value("${app.integrations.melhor-envio.default-origin-postal-code}") String defaultOriginPostalCode
  ) {
    this.productRepository = productRepository;
    this.client = client;
    this.defaultOriginPostalCode = defaultOriginPostalCode;
  }

  /** Opções de frete para 1 unidade do produto (tela do produto). */
  @Transactional(readOnly = true)
  public List<ShippingOptionDTO> calculateShipping(UUID productId, String destinationPostalCode) {
    return quote(List.of(new ShippingQuoteItemDTO(productId, 1)), destinationPostalCode);
  }

  /**
   * Opções de frete do pedido inteiro (checkout): todos os itens, com quantidade, numa
   * cotação só. O preço de cada opção já é o frete total do pedido.
   */
  @Transactional(readOnly = true)
  public List<ShippingOptionDTO> quote(List<ShippingQuoteItemDTO> items, String destinationPostalCode) {
    String destination = normalizePostalCode(destinationPostalCode);
    Map<UUID, Integer> quantities = mergeQuantities(items);
    Map<UUID, ProductModel> products = productRepository.findAllById(quantities.keySet()).stream()
            .collect(Collectors.toMap(ProductModel::getId, Function.identity()));
    if (products.size() != quantities.size()) {
      throw new ResourceNotFoundException("Produto não encontrado");
    }
    String origin = normalizePostalCode(defaultOriginPostalCode);
    // Agrupa por CEP de origem, mantendo a ordem dos itens
    Map<String, List<MelhorEnvioClient.Product>> byOrigin = new LinkedHashMap<>();
    quantities.forEach((id, quantity) -> {
      ProductModel product = products.get(id);
      byOrigin.computeIfAbsent(originOf(product, origin), key -> new ArrayList<>())
              .add(toPackage(product, quantity));
    });
    List<List<ShippingOptionDTO>> quotes = byOrigin.entrySet().stream()
            .map(entry -> client.calculate(entry.getKey(), destination, entry.getValue()))
            .toList();
    return quotes.size() == 1 ? quotes.getFirst() : combine(quotes);
  }

  /**
   * Junta cotações de origens diferentes (uma por loja): só fica o serviço que atende TODAS
   * as origens; preço = soma, prazo = o maior. Ordenado do mais barato.
   */
  static List<ShippingOptionDTO> combine(List<List<ShippingOptionDTO>> quotes) {
    Map<String, ShippingOptionDTO> merged = new LinkedHashMap<>();
    quotes.getFirst().forEach(option -> merged.put(option.id(), option));
    for (List<ShippingOptionDTO> quote : quotes.subList(1, quotes.size())) {
      Map<String, ShippingOptionDTO> byId = quote.stream()
              .collect(Collectors.toMap(ShippingOptionDTO::id, Function.identity(), (a, b) -> a));
      merged.keySet().retainAll(byId.keySet());
      merged.replaceAll((id, option) -> {
        ShippingOptionDTO other = byId.get(id);
        return new ShippingOptionDTO(id, option.name(), option.company(),
                option.price().add(other.price()),
                Math.max(days(option), days(other)),
                null);
      });
    }
    return merged.values().stream()
            .sorted(Comparator.comparing(ShippingOptionDTO::price))
            .toList();
  }

  private static int days(ShippingOptionDTO option) {
    return option.deliveryDays() == null ? 0 : option.deliveryDays();
  }

  /** CEP da loja do produto, ou o padrão se a loja não tiver (ou tiver um CEP inválido). */
  private static String originOf(ProductModel product, String fallback) {
    String postalCode = product.getStore() == null ? null : product.getStore().getOriginPostalCode();
    String digits = postalCode == null ? "" : postalCode.replaceAll("\\D", "");
    return digits.matches("\\d{8}") ? digits : fallback;
  }

  /** Frete mais barato do pedido (checkout de convidado). */
  @Transactional(readOnly = true)
  public BigDecimal calculateShippingCost(UUID productId, int quantity, String destinationPostalCode) {
    return quote(List.of(new ShippingQuoteItemDTO(productId, quantity)), destinationPostalCode).stream()
            .map(ShippingOptionDTO::price)
            .min(BigDecimal::compareTo)
            .orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Nenhuma opção de frete disponível"
            ));
  }

  private static MelhorEnvioClient.Product toPackage(ProductModel product, int quantity) {
    ShippingPackage size = ShippingPackage.of(product);
    return new MelhorEnvioClient.Product(
            product.getId().toString(),
            size.widthCm(),
            size.heightCm(),
            size.lengthCm(),
            size.weightKg(),
            product.getPrice(),
            quantity
    );
  }

  /** Junta o mesmo produto repetido e valida as quantidades (1 a 99). */
  private static Map<UUID, Integer> mergeQuantities(List<ShippingQuoteItemDTO> items) {
    if (items == null || items.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe ao menos um produto");
    }
    Map<UUID, Integer> quantities = new LinkedHashMap<>();
    for (ShippingQuoteItemDTO item : items) {
      if (item.productId() == null) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Produto inválido");
      }
      int quantity = item.quantity() == null ? 1 : item.quantity();
      quantities.merge(item.productId(), quantity, Integer::sum);
    }
    if (quantities.values().stream().anyMatch(q -> q < 1 || q > MAX_QUANTITY)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantidade deve ser de 1 a " + MAX_QUANTITY);
    }
    return quantities;
  }

  static String normalizePostalCode(String postalCode) {
    String normalized = postalCode == null ? "" : postalCode.replaceAll("\\D", "");
    if (!normalized.matches("\\d{8}")) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CEP inválido");
    }
    return normalized;
  }
}
