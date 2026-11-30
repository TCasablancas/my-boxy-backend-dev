package com.myboxydev.dev.service.seller;

import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.SellerStoreDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO.DeliveryType;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.FieldConflictException;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.UserProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Cadastro da loja: cria o perfil de vendedor ({@code seller_profiles}) do usuário logado e
 * marca o usuário como vendedor. É o pré-requisito do onboarding no Stripe Connect.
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

  public SellerStoreService(SellerProfileRepository sellerProfileRepository,
                            UserProfileRepository userProfileRepository) {
    this.sellerProfileRepository = sellerProfileRepository;
    this.userProfileRepository = userProfileRepository;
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

    try {
      seller = sellerProfileRepository.saveAndFlush(seller);
    } catch (DataIntegrityViolationException e) {
      // Outro cadastro gravou o mesmo slug, usuário ou número de fundador entre a checagem e o INSERT
      log.warn("[SellerStore] cadastro concorrente recusado pelo banco para o usuário {}", userId);
      throw new BusinessRuleException("Não foi possível concluir o cadastro agora. Tente novamente.");
    }

    user.setIsSeller(true);
    user.setHasStoreRegistered(true);
    user.setSellerProfile(seller);
    userProfileRepository.save(user);

    log.info("[SellerStore] loja {} criada (fundador: {})", seller.getId(), founder);
    return toDto(seller);
  }

  @Transactional(readOnly = true)
  public Optional<SellerStoreDTO> find(UUID userId) {
    return sellerProfileRepository.findByUserProfileId(userId).map(SellerStoreService::toDto);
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

  private static SellerStoreDTO toDto(SellerProfileEntity seller) {
    return new SellerStoreDTO(
            seller.getId(),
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
