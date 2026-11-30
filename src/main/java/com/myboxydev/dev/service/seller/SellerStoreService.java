package com.myboxydev.dev.service.seller;

import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserAddressEntity;
import com.myboxydev.dev.domain.enums.AddressType;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.SellerStoreDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO.DeliveryType;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.FieldConflictException;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.StoreRepository;
import com.myboxydev.dev.repository.UserAddressRepository;
import com.myboxydev.dev.repository.UserProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Cadastro da loja: cria o perfil de vendedor ({@code seller_profiles}) do usuário logado, a
 * loja dele no catálogo ({@code stores}, ligada por {@code seller_profile_id}) e marca o usuário
 * como vendedor. É o pré-requisito do onboarding no Stripe Connect.
 */
@Service
public class SellerStoreService {

  private static final Logger log = LoggerFactory.getLogger(SellerStoreService.class);

  /** Os primeiros 100 cadastros ganham o selo de ateliê fundador. */
  static final int FOUNDER_LIMIT = 100;
  static final String CURATION_APPROVED = "APPROVED";
  private static final int DEFAULT_RETURN_DAYS = 7;
  private static final Set<Integer> RETURN_DAYS = Set.of(7, 15, 30);
  private static final Pattern SLUG = Pattern.compile("^[a-z0-9](?:[a-z0-9-]{1,48})[a-z0-9]$");

  private final SellerProfileRepository sellerProfileRepository;
  private final UserProfileRepository userProfileRepository;
  private final StoreRepository storeRepository;
  private final UserAddressRepository userAddressRepository;

  public SellerStoreService(SellerProfileRepository sellerProfileRepository,
                            UserProfileRepository userProfileRepository,
                            StoreRepository storeRepository,
                            UserAddressRepository userAddressRepository) {
    this.sellerProfileRepository = sellerProfileRepository;
    this.userProfileRepository = userProfileRepository;
    this.storeRepository = storeRepository;
    this.userAddressRepository = userAddressRepository;
  }

  @Transactional
  public SellerStoreDTO create(UUID userId, StoreSignupRequestDTO request) {
    UserProfileEntity user = userProfileRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("Perfil do usuário não encontrado"));
    if (sellerProfileRepository.existsByUserProfileId(userId)) {
      throw new BusinessRuleException("Você já tem uma loja cadastrada");
    }

    String slug = toSlug(request.handle());
    if (sellerProfileRepository.existsBySlugIgnoreCase(slug)) {
      throw new FieldConflictException("handle", "Esse endereço de loja já está em uso");
    }
    int returnDays = request.returnPeriodDays() == null ? DEFAULT_RETURN_DAYS : request.returnPeriodDays();
    if (!RETURN_DAYS.contains(returnDays)) {
      throw new FieldValidationException("returnPeriodDays", "O prazo de devolução deve ser 7, 15 ou 30 dias");
    }

    long founders = sellerProfileRepository.countByIsFounderTrue();
    boolean founder = founders < FOUNDER_LIMIT;

    SellerProfileEntity seller = SellerProfileEntity.builder()
            .userProfile(user)
            .storeName(request.name().trim())
            .slug(slug)
            .bio(blankToNull(request.bio()))
            .ownershipType(request.ownershipType().name())
            .curationType(request.curationType().name())
            .carrierShippingEnabled(request.deliveryTypes().contains(DeliveryType.CARRIER_SHIPPING))
            .handshakeDeliveryEnabled(request.deliveryTypes().contains(DeliveryType.HAND_DELIVERY))
            .pickupEnabled(request.deliveryTypes().contains(DeliveryType.PICKUP))
            .returnPeriodDays(returnDays)
            .careInstructions(blankToNull(request.careInstructions()))
            .curationTermsAcceptedAt(OffsetDateTime.now())
            .isFounder(founder)
            .founderNumber(founder ? (int) founders + 1 : null)
            .build();

    StoreModel store;
    try {
      seller = sellerProfileRepository.saveAndFlush(seller);
      store = storeRepository.saveAndFlush(catalogStore(seller, userId));
    } catch (DataIntegrityViolationException e) {
      // Outro cadastro gravou o mesmo slug, usuário ou número de fundador entre a checagem e o INSERT
      log.warn("[SellerStore] cadastro concorrente recusado pelo banco para o usuário {}", userId);
      throw new BusinessRuleException("Não foi possível concluir o cadastro agora. Tente novamente.");
    }

    user.setIsSeller(true);
    user.setHasStoreRegistered(true);
    user.setSellerProfile(seller);
    userProfileRepository.save(user);

    log.info("[SellerStore] loja {} criada, catálogo {} (fundador: {})", seller.getId(), store.getId(), founder);
    return toDto(seller, store.getId());
  }

  @Transactional(readOnly = true)
  public Optional<SellerStoreDTO> find(UUID userId) {
    return sellerProfileRepository.findByUserProfileId(userId)
            .map(seller -> toDto(seller, storeRepository.findBySellerProfileId(seller.getId())
                    .map(StoreModel::getId).orElse(null)));
  }

  /**
   * Loja do vendedor no catálogo. Local e CEP de origem do frete saem do endereço de origem do
   * vendedor ({@code SELLER_ORIGIN}/{@code BOTH}), senão do principal, senão do mais recente.
   * Sem endereço: local vazio e CEP nulo (o frete usa o CEP padrão do BFF).
   */
  private StoreModel catalogStore(SellerProfileEntity seller, UUID userId) {
    Optional<UserAddressEntity> origin = originAddress(userAddressRepository
            .findByUserProfileIdOrderByIsPrimaryDescCreatedAtDesc(userId));
    StoreModel store = new StoreModel();
    store.setName(seller.getStoreName());
    store.setLocation(origin.map(a -> a.getCity() + " - " + a.getState()).orElse(""));
    store.setImage(seller.getLogoUrl() == null ? "" : seller.getLogoUrl());
    store.setRating(BigDecimal.ZERO);
    store.setOriginPostalCode(origin.map(a -> a.getPostalCode().replaceAll("\\D", ""))
            .filter(cep -> cep.length() == 8).orElse(null));
    store.setSellerProfileId(seller.getId());
    return store;
  }

  /** A lista já vem com o principal primeiro e depois o mais recente. */
  public static Optional<UserAddressEntity> originAddress(List<UserAddressEntity> addresses) {
    return addresses.stream()
            .filter(a -> a.getAddressType() == AddressType.SELLER_ORIGIN || a.getAddressType() == AddressType.BOTH)
            .findFirst()
            .or(() -> addresses.stream().findFirst());
  }

  /**
   * Normaliza o endereço digitado: tira o {@code @}, acentos e caixa; espaço, ponto e
   * sublinhado viram hífen. Resultado: 3 a 50 caracteres {@code [a-z0-9-]}, sem hífen nas pontas.
   */
  static String toSlug(String handle) {
    String value = Normalizer.normalize(handle.trim(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toLowerCase()
            .replaceFirst("^@+", "")
            .replaceAll("[\\s._]+", "-")
            .replaceAll("-{2,}", "-");
    if (!SLUG.matcher(value).matches()) {
      throw new FieldValidationException("handle",
              "Use de 3 a 50 letras, números ou hífens, começando e terminando com letra ou número");
    }
    return value;
  }

  private static SellerStoreDTO toDto(SellerProfileEntity seller, UUID storeId) {
    return new SellerStoreDTO(
            seller.getId(),
            storeId,
            seller.getStoreName(),
            seller.getSlug(),
            CURATION_APPROVED,
            Boolean.TRUE.equals(seller.getIsFounder()),
            seller.getFounderNumber(),
            Boolean.TRUE.equals(seller.getStripeOnboardingCompleted()));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
