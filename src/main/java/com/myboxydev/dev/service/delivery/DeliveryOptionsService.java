package com.myboxydev.dev.service.delivery;

import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserAddressEntity;
import com.myboxydev.dev.dto.DeliveryOptionDTO;
import com.myboxydev.dev.dto.ShippingOptionDTO;
import com.myboxydev.dev.dto.ShippingQuoteItemDTO;
import com.myboxydev.dev.dto.StoreDeliveryOptionsDTO;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.SellerDeliveryCityRepository;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.service.MelhorEnvioService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Formas de entrega de uma loja para um endereço:
 * <ul>
 *   <li>na região do vendedor (cidade da loja + cidades escolhidas): só locais — em mãos e retirada
 *       (se a loja ligou) e entrega própria (se todos os produtos têm valor);</li>
 *   <li>fora da região: só transportadoras cotadas com os itens da loja, SEDEX marcado de início.</li>
 * </ul>
 */
@Service
public class DeliveryOptionsService {

  private static final Logger log = LoggerFactory.getLogger(DeliveryOptionsService.class);

  public static final String CARRIER = "CARRIER";
  public static final String HAND_DELIVERY = "HAND_DELIVERY";
  public static final String PICKUP = "PICKUP";
  public static final String SELLER_DELIVERY = "SELLER_DELIVERY";

  private final SellerProfileRepository sellerProfileRepository;
  private final SellerDeliveryCityRepository cityRepository;
  private final MelhorEnvioService melhorEnvioService;

  public DeliveryOptionsService(SellerProfileRepository sellerProfileRepository,
                                SellerDeliveryCityRepository cityRepository,
                                MelhorEnvioService melhorEnvioService) {
    this.sellerProfileRepository = sellerProfileRepository;
    this.cityRepository = cityRepository;
    this.melhorEnvioService = melhorEnvioService;
  }

  /** Opções de uma loja; {@code quantities} traz só os produtos dessa loja. */
  public StoreDeliveryOptionsDTO forStore(StoreModel store, Map<ProductModel, Integer> quantities, UserAddressEntity address) {
    Optional<SellerProfileEntity> seller = store.getSellerProfileId() == null ? Optional.empty()
            : sellerProfileRepository.findById(store.getSellerProfileId())
                    .filter(s -> Boolean.TRUE.equals(s.getStripeOnboardingCompleted()));
    List<DeliveryRegion.City> cities = seller.map(s -> cityRepository.findBySellerProfileIdOrderByCityAsc(s.getId())
            .stream().map(c -> new DeliveryRegion.City(c.getCity(), c.getState())).toList()).orElse(List.of());
    boolean local = DeliveryRegion.isLocal(store.getLocation(), cities, address.getCity(), address.getState());

    List<DeliveryOptionDTO> options = new ArrayList<>();
    if (seller.isPresent()) {
      SellerProfileEntity s = seller.get();
      if (local) {
        if (Boolean.TRUE.equals(s.getHandshakeDeliveryEnabled())) {
          options.add(new DeliveryOptionDTO(HAND_DELIVERY, null, "Entrega em mãos", null, BigDecimal.ZERO, null));
        }
        if (Boolean.TRUE.equals(s.getPickupEnabled())) {
          String where = store.getLocation() == null || store.getLocation().isBlank() ? "na loja" : "em " + store.getLocation();
          options.add(new DeliveryOptionDTO(PICKUP, null, "Retirada " + where, null, BigDecimal.ZERO, null));
        }
        sellerDeliveryPrice(quantities).ifPresent(price ->
                options.add(new DeliveryOptionDTO(SELLER_DELIVERY, null, "Entrega da loja", null, price, null)));
      } else if (Boolean.TRUE.equals(s.getCarrierShippingEnabled())) {
        options.addAll(carrierOptions(quantities, address));
      }
    }
    return new StoreDeliveryOptionsDTO(store.getId(), store.getName(), store.getLocation(),
            local ? "LOCAL" : "DISTANT", options, defaultOption(options, local));
  }

  /** Entrega própria só se todos os produtos têm valor; vale o maior (uma viagem leva tudo). */
  private static Optional<BigDecimal> sellerDeliveryPrice(Map<ProductModel, Integer> quantities) {
    if (quantities.isEmpty() || quantities.keySet().stream().anyMatch(p -> p.getLocalDeliveryPrice() == null)) {
      return Optional.empty();
    }
    return quantities.keySet().stream().map(ProductModel::getLocalDeliveryPrice).max(Comparator.naturalOrder());
  }

  private List<DeliveryOptionDTO> carrierOptions(Map<ProductModel, Integer> quantities, UserAddressEntity address) {
    List<ShippingQuoteItemDTO> items = quantities.entrySet().stream()
            .map(e -> new ShippingQuoteItemDTO(e.getKey().getId(), e.getValue())).toList();
    try {
      return melhorEnvioService.quote(items, address.getPostalCode()).stream()
              .filter(o -> o.error() == null && o.price() != null)
              .sorted(Comparator.comparing(ShippingOptionDTO::price))
              .map(o -> new DeliveryOptionDTO(CARRIER, o.id(), o.name(), o.company(), o.price(), o.deliveryDays()))
              .toList();
    } catch (RuntimeException exception) {
      log.warn("[Delivery] cotação indisponível: {}", exception.getClass().getSimpleName());
      return List.of();
    }
  }

  static DeliveryOptionDTO defaultOption(List<DeliveryOptionDTO> options, boolean local) {
    if (options.isEmpty()) return null;
    if (local) return options.getFirst(); // em mãos > retirada > entrega própria (ordem de inclusão)
    return options.stream()
            .filter(o -> "SEDEX".equalsIgnoreCase(o.name()) && o.company() != null && o.company().toLowerCase().contains("correios"))
            .findFirst()
            .orElse(options.getFirst()); // já ordenadas da mais barata
  }
}
