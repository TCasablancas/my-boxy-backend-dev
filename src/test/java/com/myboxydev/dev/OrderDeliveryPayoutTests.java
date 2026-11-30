package com.myboxydev.dev;

import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.OrderDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.OrderItemModel;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.OrderRepository;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.StoreRepository;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.service.order.BuyerOrderService;
import com.myboxydev.dev.service.order.SellerOrderService;
import com.myboxydev.dev.service.payment.PayoutService;
import com.myboxydev.dev.service.payment.TransferGateway;
import com.myboxydev.dev.service.seller.SellerStoreService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Sem @Transactional: o PayoutService abre a própria transação por pedido. */
@SpringBootTest
@ActiveProfiles("test")
class OrderDeliveryPayoutTests {
  @Autowired private BuyerOrderService buyerOrders;
  @Autowired private SellerOrderService sellerOrders;
  @Autowired private PayoutService payouts;
  @Autowired private com.myboxydev.dev.service.seller.SellerDeliverySettingsService deliverySettings;
  @Autowired private SellerStoreService sellerStoreService;
  @Autowired private UserProfileRepository userProfileRepository;
  @Autowired private SellerProfileRepository sellerProfileRepository;
  @Autowired private StoreRepository storeRepository;
  @Autowired private ProductRepository productRepository;
  @Autowired private OrderRepository orderRepository;
  @MockitoBean private TransferGateway transfers;

  private UUID buyerId;
  private UUID sellerUserId;
  private StoreModel store;
  private String account;

  @BeforeEach
  void setUp() {
    reset(transfers);
    buyerId = newUser("buyer").getId();
    UserProfileEntity seller = newUser("seller");
    sellerUserId = seller.getId();
    var dto = sellerStoreService.create(sellerUserId, new StoreSignupRequestDTO("Loja " + seller.getAlias(),
            seller.getAlias().replace("_", "-"), null, StoreSignupRequestDTO.OwnershipType.SOLE_OWNER,
            StoreSignupRequestDTO.CurationType.SELF_MADE, List.of(StoreSignupRequestDTO.DeliveryType.CARRIER_SHIPPING),
            7, null, true));
    SellerProfileEntity profile = sellerProfileRepository.findById(dto.id()).orElseThrow();
    account = "acct_" + UUID.randomUUID().toString().substring(0, 8);
    profile.setStripeAccountId(account);
    profile.setStripeOnboardingCompleted(true);
    sellerProfileRepository.save(profile);
    store = storeRepository.findById(dto.storeId()).orElseThrow();
  }

  @Test
  void buyerSeesOnlyOwnPaidOrders() {
    OrderModel paid = order("PAID");
    order("PENDING");

    assertThat(buyerOrders.list(buyerId)).extracting(OrderDTO::id).containsExactly(paid.getId());
    UUID stranger = newUser("other").getId();
    assertThatThrownBy(() -> buyerOrders.get(stranger, paid.getId())).isInstanceOf(ResourceNotFoundException.class);

    OrderDTO detail = buyerOrders.get(buyerId, paid.getId());
    assertThat(detail.storeName()).isEqualTo(store.getName());
    assertThat(detail.platformFee()).isEqualByComparingTo("2.40");
    assertThat(detail.sellerNet()).isNull();
    assertThat(detail.items()).hasSize(1);
  }

  @Test
  void sellerShipsWithTrackingThenBuyerConfirms() {
    OrderModel order = order("PAID");

    assertThatThrownBy(() -> buyerOrders.confirmReceipt(buyerId, order.getId()))
            .isInstanceOf(BusinessRuleException.class).hasMessageContaining("ainda não foi enviado");

    OrderDTO shipped = sellerOrders.ship(sellerUserId, order.getId(), " qb123456789br ");
    assertThat(shipped.trackingCode()).isEqualTo("QB123456789BR");
    assertThat(shipped.shippingStatus()).isEqualTo("SHIPPED");
    assertThat(shipped.sellerNet()).isEqualByComparingTo("90.38");
    assertThat(shipped.platformFee()).isNull();
    assertThatThrownBy(() -> sellerOrders.ship(sellerUserId, order.getId(), "XX1234"))
            .isInstanceOf(BusinessRuleException.class);

    OrderDTO received = buyerOrders.confirmReceipt(buyerId, order.getId());
    assertThat(received.status()).isEqualTo("DELIVERED");
    assertThat(received.deliveredAt()).isNotNull();
    assertThat(received.payoutAvailableAt()).isEqualTo(received.deliveredAt().plus(java.time.Duration.ofDays(7)));
  }

  @Test
  void otherSellerCannotSeeOrShip() {
    OrderModel order = order("PAID");
    UserProfileEntity otherSeller = newUser("seller2");
    sellerStoreService.create(otherSeller.getId(), new StoreSignupRequestDTO("Outra", otherSeller.getAlias().replace("_", "-"),
            null, StoreSignupRequestDTO.OwnershipType.SOLE_OWNER, StoreSignupRequestDTO.CurationType.SELF_MADE,
            List.of(StoreSignupRequestDTO.DeliveryType.CARRIER_SHIPPING), 7, null, true));

    assertThat(sellerOrders.list(otherSeller.getId())).isEmpty();
    assertThatThrownBy(() -> sellerOrders.ship(otherSeller.getId(), order.getId(), "QB123"))
            .isInstanceOf(ResourceNotFoundException.class);
    assertThat(sellerOrders.list(sellerUserId)).extracting(OrderDTO::id).contains(order.getId());
  }

  @Test
  void payoutTransfersSevenDaysAfterReceiptOnce() {
    OrderModel due = delivered(8);
    OrderModel early = delivered(6);
    when(transfers.transfer(anyLong(), anyString(), anyString(), anyString(), anyString(), anyString())).thenReturn("tr_1");

    payouts.runOnce();
    payouts.runOnce();

    verify(transfers, times(1)).transfer(eq(9038L), eq(account), eq(due.getPaymentId().toString()),
            eq("py_charge"), eq(due.getOrderNumber()), eq("transfer-" + due.getId()));
    verify(transfers, never()).transfer(anyLong(), anyString(), anyString(), anyString(), eq(early.getOrderNumber()), anyString());
    OrderModel after = orderRepository.findById(due.getId()).orElseThrow();
    assertThat(after.getStripeTransferId()).isEqualTo("tr_1");
    assertThat(after.getStatus()).isEqualTo("COMPLETED");
    assertThat(after.getTransferredAt()).isNotNull();
  }

  @Test
  void failedTransferIsRetriedNextRun() {
    OrderModel due = delivered(10);
    when(transfers.transfer(anyLong(), anyString(), anyString(), anyString(), eq(due.getOrderNumber()), anyString()))
            .thenThrow(new RuntimeException("stripe down"))
            .thenReturn("tr_2");

    payouts.runOnce();
    assertThat(orderRepository.findById(due.getId()).orElseThrow().getStripeTransferId()).isNull();

    payouts.runOnce();
    assertThat(orderRepository.findById(due.getId()).orElseThrow().getStripeTransferId()).isEqualTo("tr_2");
  }

  @Test
  void sellerWithoutActiveAccountIsNotPaid() {
    OrderModel due = delivered(9);
    SellerProfileEntity profile = sellerProfileRepository.findById(store.getSellerProfileId()).orElseThrow();
    profile.setStripeOnboardingCompleted(false);
    sellerProfileRepository.save(profile);

    payouts.runOnce();

    verify(transfers, never()).transfer(anyLong(), anyString(), anyString(), anyString(), eq(due.getOrderNumber()), anyString());
  }

  @Test
  void pickupHandshakeFlow() {
    OrderModel order = order("PAID");
    order.setDeliveryType("PICKUP_LOCAL");
    order.setHandshakeCode("123456");
    orderRepository.save(order);

    assertThat(buyerOrders.get(buyerId, order.getId()).handshakeCode()).isEqualTo("123456");
    assertThat(sellerOrders.list(sellerUserId).getFirst().handshakeCode()).isNull();
    assertThatThrownBy(() -> sellerOrders.ship(sellerUserId, order.getId(), "QB123"))
            .isInstanceOf(BusinessRuleException.class);
    assertThatThrownBy(() -> sellerOrders.validateHandshake(sellerUserId, order.getId(), "123456"))
            .isInstanceOf(BusinessRuleException.class);

    assertThat(sellerOrders.dispatch(sellerUserId, order.getId()).shippingStatus()).isEqualTo("WAITING_HANDSHAKE");
    assertThatThrownBy(() -> sellerOrders.validateHandshake(sellerUserId, order.getId(), "000000"))
            .isInstanceOf(com.myboxydev.dev.exception.FieldValidationException.class);
    assertThat(orderRepository.findById(order.getId()).orElseThrow().getHandshakeAttempts()).isEqualTo(1);

    OrderDTO done = sellerOrders.validateHandshake(sellerUserId, order.getId(), "123456");
    assertThat(done.status()).isEqualTo("DELIVERED");
    assertThat(done.shippingStatus()).isEqualTo("HANDSHAKE_COMPLETED");
    assertThat(done.deliveredAt()).isNotNull();
    assertThat(buyerOrders.get(buyerId, order.getId()).handshakeCode()).isNull();
  }

  @Test
  void sellerDeliveryIsConfirmedByTheBuyer() {
    OrderModel order = order("PAID");
    order.setDeliveryType("SELLER_DELIVERY");
    orderRepository.save(order);

    assertThat(buyerOrders.get(buyerId, order.getId()).handshakeCode()).isNull();
    assertThat(sellerOrders.dispatch(sellerUserId, order.getId()).shippingStatus()).isEqualTo("SHIPPED");
    assertThatThrownBy(() -> sellerOrders.validateHandshake(sellerUserId, order.getId(), "123456"))
            .isInstanceOf(BusinessRuleException.class);

    OrderDTO received = buyerOrders.confirmReceipt(buyerId, order.getId());
    assertThat(received.status()).isEqualTo("DELIVERED");
  }

  @Test
  void deliverySettingsKeepStoreCityAndDeduplicateRegion() {
    var saved = deliverySettings.update(sellerUserId, new com.myboxydev.dev.dto.SellerDeliverySettingsDTO(true, false, null,
            List.of(new com.myboxydev.dev.dto.SellerDeliverySettingsDTO.RegionCity(" São  Vicente ", "sp"),
                    new com.myboxydev.dev.dto.SellerDeliverySettingsDTO.RegionCity("são vicente", "SP"),
                    new com.myboxydev.dev.dto.SellerDeliverySettingsDTO.RegionCity("Praia Grande", "SP"))));

    assertThat(saved.handDelivery()).isTrue();
    assertThat(saved.pickup()).isFalse();
    assertThat(saved.cities()).extracting(c -> c.city() + "/" + c.state())
            .containsExactly("Praia Grande/SP", "São Vicente/SP");

    var replaced = deliverySettings.update(sellerUserId, new com.myboxydev.dev.dto.SellerDeliverySettingsDTO(false, true, null, List.of()));
    assertThat(replaced.cities()).isEmpty();
    assertThat(deliverySettings.get(sellerUserId).pickup()).isTrue();
  }

  @Test
  void handshakeLocksAfterFiveWrongCodes() {
    OrderModel order = order("PAID");
    order.setDeliveryType("HANDSHAKE_LOCAL");
    order.setHandshakeCode("654321");
    order.setShippingStatus("WAITING_HANDSHAKE");
    orderRepository.save(order);

    for (int i = 0; i < 5; i++) {
      assertThatThrownBy(() -> sellerOrders.validateHandshake(sellerUserId, order.getId(), "111111"))
              .isInstanceOf(com.myboxydev.dev.exception.FieldValidationException.class);
    }
    assertThatThrownBy(() -> sellerOrders.validateHandshake(sellerUserId, order.getId(), "654321"))
            .isInstanceOf(BusinessRuleException.class).hasMessageContaining("suporte");
  }

  private OrderModel delivered(int daysAgo) {
    OrderModel order = order("DELIVERED");
    order.setShippingStatus("DELIVERED");
    order.setDeliveredAt(OffsetDateTime.now().minusDays(daysAgo));
    order.setStripeChargeId("py_charge");
    return orderRepository.save(order);
  }

  private OrderModel order(String status) {
    ProductModel product = new ProductModel();
    product.setName("Vela");
    product.setPrice(new BigDecimal("79.90"));
    product.setMainImage("https://img/v.jpg");
    product.setIsFavorite(false);
    product.setInStock(true);
    product.setNumSells(0);
    product.setDiscount(BigDecimal.ZERO);
    product.setReviews(0);
    product.setStore(store);
    product = productRepository.save(product);

    OrderModel order = new OrderModel();
    order.setOrderNumber("MBX-TEST-" + UUID.randomUUID().toString().substring(0, 8));
    order.setUserId(buyerId);
    order.setStoreId(store.getId());
    order.setPaymentId(UUID.randomUUID());
    order.setSubtotalAmount(new BigDecimal("79.90"));
    order.setShippingCost(new BigDecimal("10.48"));
    order.setMarketplaceFeeAmount(new BigDecimal("2.40"));
    order.setStripeFeeAmount(BigDecimal.ZERO);
    order.setTotalAmount(new BigDecimal("92.78"));
    order.setSellerNetAmount(new BigDecimal("90.38"));
    order.setPaymentMethod("PIX");
    order.setPaymentStatus("APPROVED");
    order.setStatus(status);
    order.setShippingAddress("Comprador", "Rua A", "1", null, "Centro", "Santos", "SP", "11035071");
    OrderItemModel item = new OrderItemModel();
    item.setProduct(product);
    item.setProductNameSnapshot("Vela");
    item.setQuantity(1);
    item.setUnitPrice(new BigDecimal("79.90"));
    item.setTotalPrice(new BigDecimal("79.90"));
    order.addItem(item);
    return orderRepository.save(order);
  }

  private UserProfileEntity newUser(String prefix) {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    return userProfileRepository.save(UserProfileEntity.builder()
            .id(UUID.randomUUID())
            .fullName("Usuário " + prefix)
            .alias(prefix + "_" + suffix)
            .cpfEncrypted("enc")
            .cpfHash(UUID.randomUUID().toString().replace("-", ""))
            .email(prefix + "_" + suffix + "@test.dev")
            .hasCpfRegistered(true)
            .build());
  }
}
