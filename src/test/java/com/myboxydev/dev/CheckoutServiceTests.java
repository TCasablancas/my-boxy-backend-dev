package com.myboxydev.dev;

import com.myboxydev.dev.domain.entity.PaymentEntity;
import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserAddressEntity;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.domain.enums.AddressType;
import com.myboxydev.dev.dto.CheckoutPaymentDTO;
import com.myboxydev.dev.dto.CheckoutRequestDTO;
import com.myboxydev.dev.dto.ShippingOptionDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.CartRepository;
import com.myboxydev.dev.repository.SellerDeliveryCityRepository;
import com.myboxydev.dev.domain.entity.SellerDeliveryCityEntity;
import com.myboxydev.dev.dto.DeliveryOptionsRequestDTO;
import com.myboxydev.dev.repository.OrderRepository;
import com.myboxydev.dev.repository.PaymentRepository;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.StoreRepository;
import com.myboxydev.dev.repository.UserAddressRepository;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.domain.entity.CartItemEntity;
import com.myboxydev.dev.service.MelhorEnvioService;
import com.myboxydev.dev.service.payment.CheckoutService;
import com.myboxydev.dev.service.payment.PaymentWebhookService;
import com.myboxydev.dev.service.payment.PixPaymentGateway;
import com.myboxydev.dev.service.payment.PixPaymentGateway.PaymentEvent;
import com.myboxydev.dev.service.payment.PixPaymentGateway.PixCharge;
import com.myboxydev.dev.service.seller.SellerStoreService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class CheckoutServiceTests {
  @Autowired private CheckoutService checkout;
  @Autowired private PaymentWebhookService webhook;
  @Autowired private SellerStoreService sellerStoreService;
  @Autowired private UserProfileRepository userProfileRepository;
  @Autowired private UserAddressRepository userAddressRepository;
  @Autowired private SellerProfileRepository sellerProfileRepository;
  @Autowired private StoreRepository storeRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private OrderRepository orderRepository;
  @Autowired private PaymentRepository paymentRepository;
  @Autowired private CartRepository cartRepository;
  @Autowired private SellerDeliveryCityRepository cityRepository;
  @MockitoBean private PixPaymentGateway pix;
  @MockitoBean private MelhorEnvioService melhorEnvio;

  private UUID buyerId;
  private UUID addressId;
  private StoreModel storeA;
  private StoreModel storeB;

  @BeforeEach
  void setUp() {
    when(pix.createPix(anyLong(), anyString(), any(), anyString())).thenAnswer(i ->
            new PixCharge("pi_" + UUID.randomUUID(), "000201PIX", "https://qr.png", Instant.parse("2026-12-01T12:30:00Z")));
    when(melhorEnvio.quote(any(), anyString())).thenReturn(List.of(
            new ShippingOptionDTO("1", "PAC", "Correios", new BigDecimal("20.00"), 7, null),
            new ShippingOptionDTO("2", "SEDEX", "Correios", new BigDecimal("35.00"), 3, null)));

    UserProfileEntity buyer = newUser("buyer");
    buyerId = buyer.getId();
    addressId = userAddressRepository.save(UserAddressEntity.builder()
            .userProfile(buyer).street("Rua A").number("10").neighborhood("Centro").city("Santos").state("SP")
            .postalCode("11035-071").isPrimary(true).addressType(AddressType.DELIVERY).build()).getId();

    storeA = sellerStore(true);
    storeB = sellerStore(true);
  }

  @Test
  void createsOneOrderPerStoreAndOnePixForTheTotal() {
    ProductModel a1 = product(storeA, "100.00", 5);
    ProductModel a2 = product(storeA, "50.00", 5);
    ProductModel b1 = product(storeB, "10.00", null);

    CheckoutPaymentDTO result = checkout.create(buyerId, request("1",
            item(a1, 2), item(a2, 1), item(b1, 3)));

    // Loja A: 250 + frete 20 + 3% (7,50) = 277,50; loja B: 30 + 20 + 0,90 = 50,90
    assertThat(result.total()).isEqualByComparingTo("328.40");
    assertThat(result.platformFee()).isEqualByComparingTo("8.40");
    assertThat(result.status()).isEqualTo("PENDING");
    assertThat(result.pixCopiaECola()).isEqualTo("000201PIX");
    assertThat(result.orders()).hasSize(2);
    verify(pix).createPix(eq(32840L), eq(result.paymentId().toString()), any(), eq("checkout-" + result.paymentId()));

    List<OrderModel> orders = orderRepository.findByPaymentIdOrderByOrderNumberAsc(result.paymentId());
    OrderModel orderA = orders.stream().filter(o -> o.getStoreId().equals(storeA.getId())).findFirst().orElseThrow();
    assertThat(orderA.getSubtotalAmount()).isEqualByComparingTo("250.00");
    assertThat(orderA.getShippingCost()).isEqualByComparingTo("20.00");
    assertThat(orderA.getMarketplaceFeeAmount()).isEqualByComparingTo("7.50");
    assertThat(orderA.getSellerNetAmount()).isEqualByComparingTo("270.00");
    assertThat(orderA.getTotalAmount()).isEqualByComparingTo("277.50");
    assertThat(orderA.getItems()).hasSize(2);
    assertThat(orderA.getShippingCarrierName()).isEqualTo("PAC");
    assertThat(orderA.getShippingPostalCode()).isEqualTo("11035071");
    assertThat(orderA.getRecipientName()).isEqualTo("Comprador buyer");

    assertThat(checkout.find(buyerId, result.paymentId()).orders()).hasSize(2);
  }

  @Test
  void rejectsMissingStockStoreWithoutPaymentsAndForeignAddress() {
    ProductModel few = product(storeA, "10.00", 1);
    assertThatThrownBy(() -> checkout.create(buyerId, request("1", item(few, 2))))
            .isInstanceOf(FieldValidationException.class);

    StoreModel inactive = sellerStore(false);
    ProductModel p = product(inactive, "10.00", 3);
    assertThatThrownBy(() -> checkout.create(buyerId, request("1", item(p, 1))))
            .isInstanceOf(BusinessRuleException.class).hasMessageContaining("ainda não recebe pagamentos");

    UUID other = newUser("other").getId();
    assertThatThrownBy(() -> checkout.create(other, request("1", item(few, 1))))
            .isInstanceOf(ResourceNotFoundException.class);
    verify(pix, never()).createPix(anyLong(), anyString(), any(), anyString());
  }

  @Test
  void unavailableShippingServiceIsBusinessRule() {
    ProductModel p = product(storeA, "10.00", 3);
    assertThatThrownBy(() -> checkout.create(buyerId, request("99", item(p, 1))))
            .isInstanceOf(BusinessRuleException.class).hasMessageContaining("não está disponível");
  }

  @Test
  void webhookConfirmsPaymentDecrementsStockAndClearsCart() {
    ProductModel p = product(storeA, "40.00", 2);
    cartRepository.save(CartItemEntity.builder().userId(buyerId).productId(p.getId()).quantity(2)
            .createdAt(java.time.OffsetDateTime.now()).updatedAt(java.time.OffsetDateTime.now()).build());
    CheckoutPaymentDTO result = checkout.create(buyerId, request("2", item(p, 2)));
    String intent = paymentRepository.findById(result.paymentId()).orElseThrow().getStripePaymentIntentId();

    when(pix.parseWebhook("payload", "sig")).thenReturn(Optional.of(
            new PaymentEvent("evt_paid", PaymentEvent.SUCCEEDED, intent, "ch_1")));
    webhook.handle("payload", "sig");
    webhook.handle("payload", "sig"); // reenvio: sem efeito

    PaymentEntity payment = paymentRepository.findById(result.paymentId()).orElseThrow();
    assertThat(payment.getStatus()).isEqualTo(PaymentEntity.PAID);
    assertThat(payment.getPaidAt()).isNotNull();
    OrderModel order = orderRepository.findByPaymentIdOrderByOrderNumberAsc(result.paymentId()).getFirst();
    assertThat(order.getPaymentStatus()).isEqualTo("APPROVED");
    assertThat(order.getStatus()).isEqualTo("PAID");
    assertThat(order.getStripeChargeId()).isEqualTo("ch_1");
    ProductModel after = productRepository.findById(p.getId()).orElseThrow();
    assertThat(after.getStockQuantity()).isZero();
    assertThat(after.getInStock()).isFalse();
    assertThat(cartRepository.findByUserIdOrderByCreatedAtDescProductIdDesc(buyerId)).isEmpty();
  }

  @Test
  void webhookCanceledExpiresPaymentAndCancelsOrders() {
    ProductModel p = product(storeA, "40.00", 2);
    CheckoutPaymentDTO result = checkout.create(buyerId, request("1", item(p, 1)));
    String intent = paymentRepository.findById(result.paymentId()).orElseThrow().getStripePaymentIntentId();

    when(pix.parseWebhook("p2", "s2")).thenReturn(Optional.of(
            new PaymentEvent("evt_cancel", PaymentEvent.CANCELED, intent, null)));
    webhook.handle("p2", "s2");

    assertThat(paymentRepository.findById(result.paymentId()).orElseThrow().getStatus()).isEqualTo(PaymentEntity.EXPIRED);
    OrderModel order = orderRepository.findByPaymentIdOrderByOrderNumberAsc(result.paymentId()).getFirst();
    assertThat(order.getStatus()).isEqualTo("CANCELLED");
    assertThat(order.getPaymentStatus()).isEqualTo("CANCELLED");
    assertThat(productRepository.findById(p.getId()).orElseThrow().getStockQuantity()).isEqualTo(2);
  }

  @Test
  void localStorePickupAndDistantStoreCarrierInOnePix() {
    enable(storeB, true, true, "Santos - SP");
    ProductModel a = product(storeA, "100.00", 5);
    ProductModel b = product(storeB, "50.00", 5);

    CheckoutPaymentDTO result = checkout.create(buyerId, new CheckoutRequestDTO(addressId,
            List.of(item(a, 1), item(b, 1)),
            List.of(choice(storeA, CheckoutRequestDTO.DeliveryType.CARRIER, "1"),
                    choice(storeB, CheckoutRequestDTO.DeliveryType.PICKUP, null))));

    // A: 100 + 20 (PAC) + 3,00; B: 50 + 0 + 1,50
    assertThat(result.total()).isEqualByComparingTo("174.50");
    List<OrderModel> orders = orderRepository.findByPaymentIdOrderByOrderNumberAsc(result.paymentId());
    OrderModel orderB = orders.stream().filter(o -> o.getStoreId().equals(storeB.getId())).findFirst().orElseThrow();
    assertThat(orderB.getDeliveryType()).isEqualTo("PICKUP_LOCAL");
    assertThat(orderB.getShippingCost()).isEqualByComparingTo("0");
    assertThat(orderB.getHandshakeCode()).matches("\\d{6}");
    OrderModel orderA = orders.stream().filter(o -> o.getStoreId().equals(storeA.getId())).findFirst().orElseThrow();
    assertThat(orderA.getDeliveryType()).isEqualTo("SHIPPING_CARRIER");
    assertThat(orderA.getShippingCarrierName()).isEqualTo("PAC");
    assertThat(orderA.getHandshakeCode()).isNull();
  }

  @Test
  void regionComesFromStoreCityOrSellerCities() {
    enable(storeB, true, false, "Campinas - SP");
    ProductModel b = product(storeB, "50.00", 5);

    var distant = options(b);
    assertThat(distant.region()).isEqualTo("DISTANT");
    assertThat(distant.options()).allMatch(o -> o.type().equals("CARRIER"));
    assertThat(distant.defaultOption().name()).isEqualTo("SEDEX");
    assertThatThrownBy(() -> checkout.create(buyerId, new CheckoutRequestDTO(addressId, List.of(item(b, 1)),
            List.of(choice(storeB, CheckoutRequestDTO.DeliveryType.HAND_DELIVERY, null)))))
            .isInstanceOf(BusinessRuleException.class).hasMessageContaining("não está disponível");

    // Santos entra na região escolhida pelo vendedor (sem acento/caixa importam)
    cityRepository.save(SellerDeliveryCityEntity.builder().sellerProfileId(storeB.getSellerProfileId())
            .city("SANTOS").state("SP").build());
    var local = options(b);
    assertThat(local.region()).isEqualTo("LOCAL");
    assertThat(local.options()).extracting(o -> o.type()).containsExactly("HAND_DELIVERY");
    assertThatThrownBy(() -> checkout.create(buyerId, new CheckoutRequestDTO(addressId, List.of(item(b, 1)),
            List.of(choice(storeB, CheckoutRequestDTO.DeliveryType.CARRIER, "2")))))
            .isInstanceOf(BusinessRuleException.class);

    CheckoutPaymentDTO ok = checkout.create(buyerId, new CheckoutRequestDTO(addressId, List.of(item(b, 1)),
            List.of(choice(storeB, CheckoutRequestDTO.DeliveryType.HAND_DELIVERY, null))));
    assertThat(ok.total()).isEqualByComparingTo("51.50");
  }

  @Test
  void sellerDeliveryUsesTheHighestProductPriceAndNoCode() {
    enable(storeB, false, false, "Santos - SP");
    ProductModel cheap = product(storeB, "20.00", 5);
    ProductModel pricey = product(storeB, "30.00", 5);
    cheap.setLocalDeliveryPrice(new BigDecimal("5.00"));
    pricey.setLocalDeliveryPrice(new BigDecimal("8.00"));
    productRepository.save(cheap);
    productRepository.save(pricey);

    var local = checkout.deliveryOptions(buyerId, new DeliveryOptionsRequestDTO(addressId,
            List.of(item(cheap, 1), item(pricey, 1)))).getFirst();
    assertThat(local.options()).singleElement().satisfies(o -> {
      assertThat(o.type()).isEqualTo("SELLER_DELIVERY");
      assertThat(o.price()).isEqualByComparingTo("8.00");
    });

    CheckoutPaymentDTO result = checkout.create(buyerId, new CheckoutRequestDTO(addressId,
            List.of(item(cheap, 1), item(pricey, 1)), null)); // sem escolha: opção padrão
    OrderModel order = orderRepository.findByPaymentIdOrderByOrderNumberAsc(result.paymentId()).getFirst();
    assertThat(order.getDeliveryType()).isEqualTo("SELLER_DELIVERY");
    assertThat(order.getShippingCost()).isEqualByComparingTo("8.00");
    assertThat(order.getHandshakeCode()).isNull();
  }

  @Test
  void localStoreWithoutOptionsCannotSell() {
    enable(storeB, false, false, "Santos - SP");
    ProductModel b = product(storeB, "20.00", 5);
    assertThat(options(b).options()).isEmpty();
    assertThatThrownBy(() -> checkout.create(buyerId, new CheckoutRequestDTO(addressId, List.of(item(b, 1)), null)))
            .isInstanceOf(BusinessRuleException.class).hasMessageContaining("não entrega");
  }

  private com.myboxydev.dev.dto.StoreDeliveryOptionsDTO options(ProductModel product) {
    return checkout.deliveryOptions(buyerId, new DeliveryOptionsRequestDTO(addressId, List.of(item(product, 1)))).getFirst();
  }

  private static CheckoutRequestDTO.DeliveryChoice choice(StoreModel store, CheckoutRequestDTO.DeliveryType type, String service) {
    return new CheckoutRequestDTO.DeliveryChoice(store.getId(), type, service);
  }

  private void enable(StoreModel store, boolean hand, boolean pickup, String location) {
    SellerProfileEntity seller = sellerProfileRepository.findById(store.getSellerProfileId()).orElseThrow();
    seller.setHandshakeDeliveryEnabled(hand);
    seller.setPickupEnabled(pickup);
    sellerProfileRepository.save(seller);
    store.setLocation(location);
    storeRepository.save(store);
  }

  private static CheckoutRequestDTO.CheckoutItem item(ProductModel product, int quantity) {
    return new CheckoutRequestDTO.CheckoutItem(product.getId(), quantity);
  }

  /** Transportadora no serviço [service] para todas as lojas dos itens. */
  private CheckoutRequestDTO request(String service, CheckoutRequestDTO.CheckoutItem... items) {
    List<CheckoutRequestDTO.DeliveryChoice> choices = java.util.Arrays.stream(items)
            .map(i -> productRepository.findById(i.productId()).orElseThrow().getStore().getId())
            .distinct()
            .map(store -> new CheckoutRequestDTO.DeliveryChoice(store, CheckoutRequestDTO.DeliveryType.CARRIER, service))
            .toList();
    return new CheckoutRequestDTO(addressId, List.of(items), choices);
  }

  private StoreModel sellerStore(boolean active) {
    UserProfileEntity seller = newUser("seller");
    var dto = sellerStoreService.create(seller.getId(), new StoreSignupRequestDTO("Loja " + seller.getAlias(),
            seller.getAlias().replace("_", "-"), null, StoreSignupRequestDTO.OwnershipType.SOLE_OWNER,
            StoreSignupRequestDTO.CurationType.SELF_MADE, List.of(StoreSignupRequestDTO.DeliveryType.CARRIER_SHIPPING),
            7, null, true));
    SellerProfileEntity profile = sellerProfileRepository.findById(dto.id()).orElseThrow();
    profile.setStripeAccountId(active ? "acct_" + UUID.randomUUID().toString().substring(0, 8) : null);
    profile.setStripeOnboardingCompleted(active);
    sellerProfileRepository.save(profile);
    return storeRepository.findById(dto.storeId()).orElseThrow();
  }

  private ProductModel product(StoreModel store, String price, Integer stock) {
    ProductModel product = new ProductModel();
    product.setName("Produto " + UUID.randomUUID().toString().substring(0, 4));
    product.setPrice(new BigDecimal(price));
    product.setMainImage("https://img/p.jpg");
    product.setIsFavorite(false);
    product.setInStock(true);
    product.setNumSells(0);
    product.setDiscount(BigDecimal.ZERO);
    product.setReviews(0);
    product.setStore(store);
    product.setStockQuantity(stock);
    return productRepository.save(product);
  }

  private UserProfileEntity newUser(String prefix) {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    return userProfileRepository.save(UserProfileEntity.builder()
            .id(UUID.randomUUID())
            .fullName("Comprador " + prefix)
            .alias(prefix + "_" + suffix)
            .cpfEncrypted("enc")
            .cpfHash(UUID.randomUUID().toString().replace("-", ""))
            .email(prefix + "_" + suffix + "@test.dev")
            .hasCpfRegistered(true)
            .build());
  }
}
