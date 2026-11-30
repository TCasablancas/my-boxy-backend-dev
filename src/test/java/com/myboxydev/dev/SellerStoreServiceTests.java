package com.myboxydev.dev;

import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserAddressEntity;
import com.myboxydev.dev.domain.enums.AddressType;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.SellerStoreDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO.CurationType;
import com.myboxydev.dev.dto.StoreSignupRequestDTO.DeliveryType;
import com.myboxydev.dev.dto.StoreSignupRequestDTO.OwnershipType;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.FieldConflictException;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.StoreRepository;
import com.myboxydev.dev.repository.UserAddressRepository;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.service.seller.SellerStoreService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SellerStoreServiceTests {
  @Autowired
  private SellerStoreService service;
  @Autowired
  private SellerProfileRepository sellerProfileRepository;
  @Autowired
  private UserProfileRepository userProfileRepository;
  @Autowired
  private StoreRepository storeRepository;
  @Autowired
  private UserAddressRepository userAddressRepository;

  @Test
  void createsSellerProfileAndMarksUserAsSeller() {
    UserProfileEntity user = newUser();
    long foundersBefore = sellerProfileRepository.countByIsFounderTrue();

    SellerStoreDTO store = service.create(user.getId(), request("@Ateliê Barro Vivo",
            List.of(DeliveryType.PICKUP, DeliveryType.HAND_DELIVERY), 15));

    assertThat(store.name()).isEqualTo("Ateliê Barro Vivo");
    assertThat(store.slug()).isEqualTo("atelie-barro-vivo");
    assertThat(store.curationStatus()).isEqualTo("APPROVED");
    assertThat(store.isFounder()).isTrue();
    assertThat(store.founderNumber()).isEqualTo((int) foundersBefore + 1);
    assertThat(store.stripeOnboardingCompleted()).isFalse();

    SellerProfileEntity saved = sellerProfileRepository.findByUserProfileId(user.getId()).orElseThrow();
    assertThat(saved.getPickupEnabled()).isTrue();
    assertThat(saved.getHandshakeDeliveryEnabled()).isTrue();
    assertThat(saved.getCarrierShippingEnabled()).isFalse();
    assertThat(saved.getReturnPeriodDays()).isEqualTo(15);
    assertThat(saved.getOwnershipType()).isEqualTo("SOLE_OWNER");
    assertThat(saved.getCurationType()).isEqualTo("SELF_MADE");
    assertThat(saved.getCurationTermsAcceptedAt()).isNotNull();
    assertThat(saved.getBio()).isNull();

    UserProfileEntity reloaded = userProfileRepository.findById(user.getId()).orElseThrow();
    assertThat(reloaded.getIsSeller()).isTrue();
    assertThat(reloaded.getHasStoreRegistered()).isTrue();
    assertThat(service.find(user.getId())).contains(store);

    StoreModel catalog = storeRepository.findById(store.storeId()).orElseThrow();
    assertThat(catalog.getSellerProfileId()).isEqualTo(saved.getId());
    assertThat(catalog.getName()).isEqualTo("Ateliê Barro Vivo");
    assertThat(catalog.getLocation()).isEmpty();
    assertThat(catalog.getImage()).isEmpty();
    assertThat(catalog.getRating()).isEqualByComparingTo("0");
    assertThat(catalog.getOriginPostalCode()).isNull();
  }

  @Test
  void catalogStoreUsesSellerOriginAddressOverPrimary() {
    UserProfileEntity user = newUser();
    address(user, "Santos", "SP", "11035-071", true, AddressType.DELIVERY);
    address(user, "Campinas", "SP", "13010-000", false, AddressType.SELLER_ORIGIN);

    SellerStoreDTO store = service.create(user.getId(), request(uniqueHandle(), List.of(DeliveryType.PICKUP), 7));

    StoreModel catalog = storeRepository.findById(store.storeId()).orElseThrow();
    assertThat(catalog.getLocation()).isEqualTo("Campinas - SP");
    assertThat(catalog.getOriginPostalCode()).isEqualTo("13010000");
  }

  @Test
  void catalogStoreFallsBackToPrimaryAddress() {
    UserProfileEntity user = newUser();
    address(user, "Santos", "SP", "11035-071", true, AddressType.DELIVERY);

    SellerStoreDTO store = service.create(user.getId(), request(uniqueHandle(), List.of(DeliveryType.PICKUP), 7));

    StoreModel catalog = storeRepository.findById(store.storeId()).orElseThrow();
    assertThat(catalog.getLocation()).isEqualTo("Santos - SP");
    assertThat(catalog.getOriginPostalCode()).isEqualTo("11035071");
  }

  private void address(UserProfileEntity user, String city, String state, String cep, boolean primary, AddressType type) {
    userAddressRepository.save(UserAddressEntity.builder()
            .userProfile(user)
            .street("Rua Teste")
            .number("1")
            .neighborhood("Centro")
            .city(city)
            .state(state)
            .postalCode(cep)
            .isPrimary(primary)
            .addressType(type)
            .build());
  }

  @Test
  void returnPeriodDefaultsToSevenDays() {
    UserProfileEntity user = newUser();
    service.create(user.getId(), request(uniqueHandle(), List.of(DeliveryType.CARRIER_SHIPPING), null));

    SellerProfileEntity saved = sellerProfileRepository.findByUserProfileId(user.getId()).orElseThrow();
    assertThat(saved.getReturnPeriodDays()).isEqualTo(7);
    assertThat(saved.getCarrierShippingEnabled()).isTrue();
  }

  @Test
  void secondStoreForSameUserIsRejected() {
    UserProfileEntity user = newUser();
    service.create(user.getId(), request(uniqueHandle(), List.of(DeliveryType.PICKUP), 7));

    assertThatThrownBy(() -> service.create(user.getId(), request(uniqueHandle(), List.of(DeliveryType.PICKUP), 7)))
            .isInstanceOf(BusinessRuleException.class)
            .isNotInstanceOf(FieldConflictException.class);
  }

  @Test
  void takenHandleIsAFieldConflict() {
    String handle = uniqueHandle();
    service.create(newUser().getId(), request(handle, List.of(DeliveryType.PICKUP), 7));

    assertThatThrownBy(() -> service.create(newUser().getId(), request(handle.toUpperCase(), List.of(DeliveryType.PICKUP), 7)))
            .isInstanceOfSatisfying(FieldConflictException.class, e -> assertThat(e.getField()).isEqualTo("handle"));
  }

  @Test
  void invalidHandleAndReturnPeriodAreFieldErrors() {
    UUID user = newUser().getId();
    assertThatThrownBy(() -> service.create(user, request("ab", List.of(DeliveryType.PICKUP), 7)))
            .isInstanceOfSatisfying(FieldValidationException.class, e -> assertThat(e.getField()).isEqualTo("handle"));
    assertThatThrownBy(() -> service.create(user, request("loja!", List.of(DeliveryType.PICKUP), 7)))
            .isInstanceOf(FieldValidationException.class);
    assertThatThrownBy(() -> service.create(user, request(uniqueHandle(), List.of(DeliveryType.PICKUP), 10)))
            .isInstanceOfSatisfying(FieldValidationException.class,
                    e -> assertThat(e.getField()).isEqualTo("returnPeriodDays"));
  }

  @Test
  void unknownUserIsNotFound() {
    assertThatThrownBy(() -> service.create(UUID.randomUUID(), request(uniqueHandle(), List.of(DeliveryType.PICKUP), 7)))
            .isInstanceOf(ResourceNotFoundException.class);
  }

  private static StoreSignupRequestDTO request(String handle, List<DeliveryType> delivery, Integer returnDays) {
    String name = handle.startsWith("@") ? handle.substring(1) : "Loja " + handle;
    return new StoreSignupRequestDTO(name, handle, "  ", OwnershipType.SOLE_OWNER, CurationType.SELF_MADE,
            delivery, returnDays, "Lavar à mão", true);
  }

  private static String uniqueHandle() {
    return "loja-" + UUID.randomUUID().toString().substring(0, 8);
  }

  private UserProfileEntity newUser() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    return userProfileRepository.save(UserProfileEntity.builder()
            .id(UUID.randomUUID())
            .fullName("Vendedora Teste")
            .alias("seller_" + suffix)
            .cpfEncrypted("enc")
            .cpfHash(UUID.randomUUID().toString().replace("-", ""))
            .email("seller_" + suffix + "@test.dev")
            .hasCpfRegistered(true)
            .build());
  }
}
