package com.myboxydev.dev.service.seller;

import com.myboxydev.dev.domain.entity.SellerDeliveryCityEntity;
import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.dto.SellerDeliverySettingsDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.repository.SellerDeliveryCityRepository;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.StoreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Configuração de entrega local da loja do usuário logado. */
@Service
public class SellerDeliverySettingsService {
  private final SellerProfileRepository sellerProfileRepository;
  private final SellerDeliveryCityRepository cityRepository;
  private final StoreRepository storeRepository;

  public SellerDeliverySettingsService(SellerProfileRepository sellerProfileRepository,
                                       SellerDeliveryCityRepository cityRepository,
                                       StoreRepository storeRepository) {
    this.sellerProfileRepository = sellerProfileRepository;
    this.cityRepository = cityRepository;
    this.storeRepository = storeRepository;
  }

  @Transactional(readOnly = true)
  public SellerDeliverySettingsDTO get(UUID userId) {
    return toDto(requireSeller(userId));
  }

  /** Substitui as cidades da região (repetidas são ignoradas) e liga/desliga em mãos e retirada. */
  @Transactional
  public SellerDeliverySettingsDTO update(UUID userId, SellerDeliverySettingsDTO request) {
    SellerProfileEntity seller = requireSeller(userId);
    seller.setHandshakeDeliveryEnabled(request.handDelivery());
    seller.setPickupEnabled(request.pickup());
    sellerProfileRepository.save(seller);

    Map<String, SellerDeliverySettingsDTO.RegionCity> unique = new LinkedHashMap<>();
    for (SellerDeliverySettingsDTO.RegionCity city : request.cities()) {
      String name = city.city().trim().replaceAll("\\s+", " ");
      String state = city.state().trim().toUpperCase();
      unique.putIfAbsent(name.toLowerCase() + "|" + state, new SellerDeliverySettingsDTO.RegionCity(name, state));
    }
    cityRepository.deleteBySellerProfileId(seller.getId());
    cityRepository.flush();
    for (SellerDeliverySettingsDTO.RegionCity city : unique.values()) {
      cityRepository.save(SellerDeliveryCityEntity.builder()
              .sellerProfileId(seller.getId()).city(city.city()).state(city.state()).build());
    }
    return toDto(seller);
  }

  private SellerDeliverySettingsDTO toDto(SellerProfileEntity seller) {
    String storeCity = storeRepository.findBySellerProfileId(seller.getId()).map(s -> s.getLocation()).orElse(null);
    return new SellerDeliverySettingsDTO(
            Boolean.TRUE.equals(seller.getHandshakeDeliveryEnabled()),
            Boolean.TRUE.equals(seller.getPickupEnabled()),
            storeCity == null || storeCity.isBlank() ? null : storeCity,
            cityRepository.findBySellerProfileIdOrderByCityAsc(seller.getId()).stream()
                    .map(c -> new SellerDeliverySettingsDTO.RegionCity(c.getCity(), c.getState())).toList());
  }

  private SellerProfileEntity requireSeller(UUID userId) {
    return sellerProfileRepository.findByUserProfileId(userId)
            .orElseThrow(() -> new BusinessRuleException("Você ainda não tem loja"));
  }
}
