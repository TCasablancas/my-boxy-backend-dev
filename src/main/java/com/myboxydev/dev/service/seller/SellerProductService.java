package com.myboxydev.dev.service.seller;

import com.myboxydev.dev.domain.entity.ProductMediaEntity;
import com.myboxydev.dev.domain.enums.ProductMediaType;
import com.myboxydev.dev.dto.ProductCreateRequestDTO;
import com.myboxydev.dev.dto.ProductCreateRequestDTO.SaleType;
import com.myboxydev.dev.dto.ProductImageDTO;
import com.myboxydev.dev.dto.SellerProductDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.model.SubcategoryModel;
import com.myboxydev.dev.repository.ProductMediaRepository;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.StoreRepository;
import com.myboxydev.dev.repository.SubcategoryRepository;
import com.myboxydev.dev.service.storage.SupabaseStorageClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * Cadastro de produto pelo vendedor: fotos no Supabase Storage (bucket público
 * {@value #BUCKET}) e produto na loja do vendedor no catálogo ({@code stores}).
 */
@Service
public class SellerProductService {

  private static final Logger log = LoggerFactory.getLogger(SellerProductService.class);

  static final String BUCKET = "product-media";
  static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

  private final SellerProfileRepository sellerProfileRepository;
  private final StoreRepository storeRepository;
  private final SubcategoryRepository subcategoryRepository;
  private final ProductRepository productRepository;
  private final ProductMediaRepository productMediaRepository;
  private final SupabaseStorageClient storage;

  public SellerProductService(SellerProfileRepository sellerProfileRepository,
                              StoreRepository storeRepository,
                              SubcategoryRepository subcategoryRepository,
                              ProductRepository productRepository,
                              ProductMediaRepository productMediaRepository,
                              SupabaseStorageClient storage) {
    this.sellerProfileRepository = sellerProfileRepository;
    this.storeRepository = storeRepository;
    this.subcategoryRepository = subcategoryRepository;
    this.productRepository = productRepository;
    this.productMediaRepository = productMediaRepository;
    this.storage = storage;
  }

  /** Salva uma foto em {@code product-media/{storeId}/{uuid}.{ext}} e devolve a URL pública. */
  @Transactional(readOnly = true)
  public ProductImageDTO uploadImage(UUID userId, byte[] content) {
    StoreModel store = requireStore(userId);
    if (content == null || content.length == 0) {
      throw new FieldValidationException("file", "Envie uma imagem");
    }
    if (content.length > MAX_IMAGE_BYTES) {
      throw new FieldValidationException("file", "A imagem pode ter até 5 MB");
    }
    ImageType type = ImageType.detect(content);
    if (type == null) {
      throw new FieldValidationException("file", "Use uma imagem JPG, PNG ou WEBP");
    }
    String path = store.getId() + "/" + UUID.randomUUID() + "." + type.extension;
    return new ProductImageDTO(storage.upload(BUCKET, path, content, type.contentType));
  }

  @Transactional
  public SellerProductDTO create(UUID userId, ProductCreateRequestDTO request) {
    StoreModel store = requireStore(userId);
    SubcategoryModel subcategory = subcategoryRepository.findById(request.subcategoryId())
            .orElseThrow(() -> new FieldValidationException("subcategoryId", "Subcategoria não encontrada"));

    String ownPrefix = storage.publicUrl(BUCKET, store.getId() + "/");
    List<String> images = request.imageUrls().stream().map(String::trim).toList();
    if (images.stream().anyMatch(url -> !url.startsWith(ownPrefix) || url.length() == ownPrefix.length())) {
      throw new FieldValidationException("imageUrls", "Envie as fotos pelo app antes de cadastrar o produto");
    }

    boolean madeToOrder = request.saleType() == SaleType.MADE_TO_ORDER;
    if (madeToOrder && request.preparationDays() == null) {
      throw new FieldValidationException("preparationDays", "Informe o prazo de produção");
    }
    boolean singlePiece = Boolean.TRUE.equals(request.singlePiece());
    int stock = singlePiece ? 1 : request.stockQuantity() == null ? 0 : request.stockQuantity();
    if (!madeToOrder && stock == 0) {
      throw new FieldValidationException("stockQuantity", "Informe o estoque de pronta entrega");
    }

    ProductModel product = new ProductModel();
    product.setName(request.name().trim());
    product.setDescription(blankToNull(request.description()));
    product.setPrice(request.price().setScale(2, RoundingMode.HALF_UP));
    product.setDiscount(request.discountPercentage() == null
            ? BigDecimal.ZERO : request.discountPercentage().setScale(2, RoundingMode.HALF_UP));
    product.setMainImage(images.getFirst());
    product.setIsFavorite(false);
    product.setIsCustom(madeToOrder);
    product.setInStock(madeToOrder || stock > 0);
    product.setNumSells(0);
    product.setReviews(0);
    product.setWeight(request.weightGrams());
    // Formato lido pelo ShippingPackage (frete): largura x altura x comprimento
    product.setDimensions(request.widthCm() + " x " + request.heightCm() + " x " + request.lengthCm() + " cm");
    product.setStore(store);
    product.setSubcategory(subcategory);
    product.setStockQuantity(stock);
    product.setIsSinglePiece(singlePiece);
    product.setSaleType(request.saleType().name());
    product.setPreparationDays(request.preparationDays());
    product.setLocalDeliveryPrice(request.localDeliveryPrice() == null
            ? null : request.localDeliveryPrice().setScale(2, RoundingMode.HALF_UP));
    product = productRepository.save(product);

    for (int i = 0; i < images.size(); i++) {
      productMediaRepository.save(ProductMediaEntity.builder()
              .productId(product.getId())
              .mediaType(ProductMediaType.IMAGE)
              .url(images.get(i))
              .position((short) i)
              .build());
    }
    log.info("[SellerProduct] produto {} criado na loja {}", product.getId(), store.getId());
    return new SellerProductDTO(product.getId(), product.getName(), store.getId());
  }

  private StoreModel requireStore(UUID userId) {
    return sellerProfileRepository.findByUserProfileId(userId)
            .flatMap(seller -> storeRepository.findBySellerProfileId(seller.getId()))
            .orElseThrow(() -> new BusinessRuleException("Cadastre sua loja antes de cadastrar produtos"));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  /** Tipo pela assinatura dos bytes, não pelo nome ou content type informado. */
  enum ImageType {
    JPEG("jpg", "image/jpeg"), PNG("png", "image/png"), WEBP("webp", "image/webp");

    final String extension;
    final String contentType;

    ImageType(String extension, String contentType) {
      this.extension = extension;
      this.contentType = contentType;
    }

    static ImageType detect(byte[] b) {
      if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return JPEG;
      if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
              && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) return PNG;
      if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
              && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return WEBP;
      return null;
    }
  }
}
