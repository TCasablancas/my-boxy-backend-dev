package com.myboxydev.dev;

import com.myboxydev.dev.domain.entity.ProductMediaEntity;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.ProductCreateRequestDTO;
import com.myboxydev.dev.dto.ProductCreateRequestDTO.SaleType;
import com.myboxydev.dev.dto.SellerProductDTO;
import com.myboxydev.dev.dto.SellerStoreDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.model.CategoryModel;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.model.SubcategoryModel;
import com.myboxydev.dev.repository.ProductMediaRepository;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.service.seller.SellerProductService;
import com.myboxydev.dev.service.seller.SellerStoreService;
import com.myboxydev.dev.service.storage.SupabaseStorageClient;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class SellerProductServiceTests {
  private static final String PUBLIC = "https://x.supabase.co/storage/v1/object/public/product-media/";
  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};

  @Autowired private SellerProductService service;
  @Autowired private SellerStoreService storeService;
  @Autowired private UserProfileRepository userProfileRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private ProductMediaRepository productMediaRepository;
  @Autowired private EntityManager em;
  @MockitoBean private SupabaseStorageClient storage;

  private UUID userId;
  private UUID storeId;
  private SubcategoryModel subcategory;

  @BeforeEach
  void setUp() {
    when(storage.publicUrl(anyString(), anyString())).thenAnswer(i -> PUBLIC + i.getArgument(1));
    when(storage.upload(anyString(), anyString(), any(), anyString()))
            .thenAnswer(i -> PUBLIC + i.getArgument(1));

    userId = newUser().getId();
    SellerStoreDTO store = storeService.create(userId, new StoreSignupRequestDTO("Ateliê", "atelie-" + userId.toString().substring(0, 8),
            null, StoreSignupRequestDTO.OwnershipType.SOLE_OWNER, StoreSignupRequestDTO.CurationType.SELF_MADE,
            List.of(StoreSignupRequestDTO.DeliveryType.CARRIER_SHIPPING), 7, null, true));
    storeId = store.storeId();

    CategoryModel category = new CategoryModel();
    category.setName("Casa");
    category.setSlug("casa-" + userId);
    category.setSortOrder(0);
    em.persist(category);
    subcategory = new SubcategoryModel();
    subcategory.setCategory(category);
    subcategory.setName("Velas");
    subcategory.setSlug("velas-" + userId);
    subcategory.setSortOrder(0);
    em.persist(subcategory);
  }

  @Test
  void uploadDetectsTypeAndSavesUnderTheStore() {
    String url = service.uploadImage(userId, PNG).url();

    assertThat(url).startsWith(PUBLIC + storeId + "/").endsWith(".png");
    verify(storage).upload(eq("product-media"), startsWith(storeId + "/"), eq(PNG), eq("image/png"));
  }

  @Test
  void uploadRejectsNonImagesAndBigFiles() {
    assertThatThrownBy(() -> service.uploadImage(userId, "%PDF-1.7".getBytes()))
            .isInstanceOf(FieldValidationException.class);
    assertThatThrownBy(() -> service.uploadImage(userId, new byte[5 * 1024 * 1024 + 1]))
            .isInstanceOf(FieldValidationException.class);
  }

  @Test
  void withoutStoreIsBusinessRule() {
    UUID noStore = newUser().getId();
    assertThatThrownBy(() -> service.uploadImage(noStore, PNG)).isInstanceOf(BusinessRuleException.class);
    assertThatThrownBy(() -> service.create(noStore, request(List.of(image()), SaleType.READY_TO_SHIP, null, false, 3)))
            .isInstanceOf(BusinessRuleException.class);
  }

  @Test
  void createsProductWithMediaInSellerStore() {
    String first = image();
    String second = image();

    SellerProductDTO created = service.create(userId, request(List.of(first, second), SaleType.READY_TO_SHIP, 2, false, 5));

    ProductModel product = productRepository.findById(created.id()).orElseThrow();
    assertThat(created.storeId()).isEqualTo(storeId);
    assertThat(product.getStore().getId()).isEqualTo(storeId);
    assertThat(product.getSubcategory().getId()).isEqualTo(subcategory.getId());
    assertThat(product.getMainImage()).isEqualTo(first);
    assertThat(product.getPrice()).isEqualByComparingTo("59.90");
    assertThat(product.getDiscount()).isEqualByComparingTo("10.00");
    assertThat(product.getWeight()).isEqualTo(350);
    assertThat(product.getDimensions()).isEqualTo("10 x 12 x 14 cm");
    assertThat(product.getStockQuantity()).isEqualTo(5);
    assertThat(product.getInStock()).isTrue();
    assertThat(product.getIsCustom()).isFalse();
    assertThat(product.getSaleType()).isEqualTo("READY_TO_SHIP");
    assertThat(product.getLocalDeliveryPrice()).isEqualByComparingTo("8.00");
    assertThat(productMediaRepository.findByProductIdOrderByPositionAsc(product.getId()))
            .extracting(ProductMediaEntity::getUrl).containsExactly(first, second);
  }

  @Test
  void singlePieceForcesStockOneAndMadeToOrderNeedsDays() {
    SellerProductDTO single = service.create(userId, request(List.of(image()), SaleType.READY_TO_SHIP, null, true, 9));
    assertThat(productRepository.findById(single.id()).orElseThrow().getStockQuantity()).isEqualTo(1);

    assertThatThrownBy(() -> service.create(userId, request(List.of(image()), SaleType.MADE_TO_ORDER, null, false, 0)))
            .isInstanceOfSatisfying(FieldValidationException.class, e -> assertThat(e.getField()).isEqualTo("preparationDays"));

    SellerProductDTO custom = service.create(userId, request(List.of(image()), SaleType.MADE_TO_ORDER, 15, false, 0));
    ProductModel product = productRepository.findById(custom.id()).orElseThrow();
    assertThat(product.getInStock()).isTrue();
    assertThat(product.getIsCustom()).isTrue();
    assertThat(product.getPreparationDays()).isEqualTo(15);
  }

  @Test
  void readyToShipWithoutStockIsRejected() {
    assertThatThrownBy(() -> service.create(userId, request(List.of(image()), SaleType.READY_TO_SHIP, null, false, 0)))
            .isInstanceOfSatisfying(FieldValidationException.class, e -> assertThat(e.getField()).isEqualTo("stockQuantity"));
  }

  @Test
  void rejectsImagesFromAnotherStoreAndUnknownSubcategory() {
    String foreign = PUBLIC + UUID.randomUUID() + "/a.png";
    assertThatThrownBy(() -> service.create(userId, request(List.of(foreign), SaleType.READY_TO_SHIP, null, false, 1)))
            .isInstanceOfSatisfying(FieldValidationException.class, e -> assertThat(e.getField()).isEqualTo("imageUrls"));

    ProductCreateRequestDTO unknown = new ProductCreateRequestDTO("Vela", null, UUID.randomUUID(), new BigDecimal("10"),
            null, List.of(image()), 100, 5, 5, 5, SaleType.READY_TO_SHIP, null, false, 1, null);
    assertThatThrownBy(() -> service.create(userId, unknown))
            .isInstanceOfSatisfying(FieldValidationException.class, e -> assertThat(e.getField()).isEqualTo("subcategoryId"));
  }

  @Test
  void uploadNeverCallsStorageForInvalidFile() {
    UUID noStore = newUser().getId();
    try {
      service.uploadImage(noStore, PNG);
    } catch (BusinessRuleException ignored) {
      // esperado
    }
    verify(storage, org.mockito.Mockito.never()).upload(anyString(), anyString(), any(), anyString());
  }

  private String image() {
    return PUBLIC + storeId + "/" + UUID.randomUUID() + ".jpg";
  }

  private ProductCreateRequestDTO request(List<String> images, SaleType saleType, Integer days, boolean single, int stock) {
    return new ProductCreateRequestDTO(" Vela de soja ", "Feita à mão", subcategory.getId(), new BigDecimal("59.9"),
            new BigDecimal("10"), images, 350, 10, 12, 14, saleType, days, single, stock, new BigDecimal("8"));
  }

  private UserProfileEntity newUser() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    return userProfileRepository.save(UserProfileEntity.builder()
            .id(UUID.randomUUID())
            .fullName("Vendedora Teste")
            .alias("prod_" + suffix)
            .cpfEncrypted("enc")
            .cpfHash(UUID.randomUUID().toString().replace("-", ""))
            .email("prod_" + suffix + "@test.dev")
            .hasCpfRegistered(true)
            .build());
  }
}
