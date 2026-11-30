package com.myboxydev.dev.service.payment;

import com.myboxydev.dev.domain.entity.PaymentEntity;
import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserAddressEntity;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.CheckoutPaymentDTO;
import com.myboxydev.dev.dto.CheckoutRequestDTO;
import com.myboxydev.dev.dto.DeliveryOptionsRequestDTO;
import com.myboxydev.dev.dto.StoreDeliveryOptionsDTO;
import com.myboxydev.dev.dto.ShippingOptionDTO;
import com.myboxydev.dev.dto.ShippingQuoteItemDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.model.OrderItemModel;
import com.myboxydev.dev.model.OrderModel;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.repository.OrderRepository;
import com.myboxydev.dev.repository.PaymentRepository;
import com.myboxydev.dev.repository.ProductRepository;
import com.myboxydev.dev.repository.SellerProfileRepository;
import com.myboxydev.dev.repository.UserAddressRepository;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.service.MelhorEnvioService;
import com.myboxydev.dev.service.payment.PixPaymentGateway.PixCharge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.time.Year;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Checkout do carrinho com Pix: um pedido por loja e um único pagamento (PaymentIntent) do total.
 * O comprador paga produtos + frete + taxa MyBoxy; o vendedor recebe produtos + frete da loja
 * (repasse depois da entrega, etapa B). Valores sempre recalculados aqui, nunca vindos do app.
 */
@Service
public class CheckoutService {

  private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

  /** Taxa MyBoxy sobre o valor dos produtos, paga pelo comprador. */
  public static final BigDecimal PLATFORM_FEE_RATE = new BigDecimal("0.03");
  /** Mínimo do Pix na Stripe. */
  static final BigDecimal PIX_MIN = new BigDecimal("0.50");
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final String ORDER_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";

  private final UserAddressRepository userAddressRepository;
  private final UserProfileRepository userProfileRepository;
  private final ProductRepository productRepository;
  private final SellerProfileRepository sellerProfileRepository;
  private final OrderRepository orderRepository;
  private final PaymentRepository paymentRepository;
  private final MelhorEnvioService melhorEnvioService;
  private final PixPaymentGateway pix;

  public CheckoutService(UserAddressRepository userAddressRepository,
                         UserProfileRepository userProfileRepository,
                         ProductRepository productRepository,
                         SellerProfileRepository sellerProfileRepository,
                         OrderRepository orderRepository,
                         PaymentRepository paymentRepository,
                         MelhorEnvioService melhorEnvioService,
                         PixPaymentGateway pix) {
    this.userAddressRepository = userAddressRepository;
    this.userProfileRepository = userProfileRepository;
    this.productRepository = productRepository;
    this.sellerProfileRepository = sellerProfileRepository;
    this.orderRepository = orderRepository;
    this.paymentRepository = paymentRepository;
    this.melhorEnvioService = melhorEnvioService;
    this.pix = pix;
  }

  @Transactional
  public CheckoutPaymentDTO create(UUID userId, CheckoutRequestDTO request) {
    UserProfileEntity buyer = userProfileRepository.findById(userId)
            .orElseThrow(() -> new ResourceNotFoundException("Perfil do usuário não encontrado"));
    UserAddressEntity address = userAddressRepository.findByIdAndUserProfileId(request.addressId(), userId)
            .orElseThrow(() -> new ResourceNotFoundException("Endereço não encontrado"));

    Map<UUID, Integer> quantities = new LinkedHashMap<>();
    for (CheckoutRequestDTO.CheckoutItem item : request.items()) {
      quantities.merge(item.productId(), item.quantity(), Integer::sum);
    }

    // Agrupa por loja, validando produto, disponibilidade e estoque
    Map<UUID, List<ProductModel>> byStore = new LinkedHashMap<>();
    Map<UUID, StoreModel> stores = new LinkedHashMap<>();
    for (Map.Entry<UUID, Integer> entry : quantities.entrySet()) {
      ProductModel product = productRepository.findById(entry.getKey())
              .orElseThrow(() -> new FieldValidationException("items", "Um produto do carrinho não existe mais"));
      Integer stock = product.getStockQuantity();
      if (!Boolean.TRUE.equals(product.getInStock()) || (stock != null && !"MADE_TO_ORDER".equals(product.getSaleType())
              && stock < entry.getValue())) {
        throw new FieldValidationException("items", "Estoque insuficiente para \"" + product.getName() + "\"");
      }
      StoreModel store = product.getStore();
      stores.putIfAbsent(store.getId(), store);
      byStore.computeIfAbsent(store.getId(), id -> new ArrayList<>()).add(product);
    }
    Map<UUID, SellerProfileEntity> sellers = new LinkedHashMap<>();
    for (StoreModel store : stores.values()) {
      sellers.put(store.getId(), activeSeller(store));
    }
    Map<UUID, CheckoutRequestDTO.DeliveryType> choices = new LinkedHashMap<>();
    if (request.deliveries() != null) {
      for (CheckoutRequestDTO.DeliveryChoice choice : request.deliveries()) choices.put(choice.storeId(), choice.type());
    }

    String postalCode = address.getPostalCode().replaceAll("\\D", "");
    PaymentEntity payment = paymentRepository.save(PaymentEntity.builder()
            .userId(userId)
            .amount(BigDecimal.ONE) // provisório: o total real é gravado abaixo
            .platformFeeAmount(BigDecimal.ZERO)
            .build());

    List<OrderModel> orders = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    BigDecimal fees = BigDecimal.ZERO;
    for (Map.Entry<UUID, List<ProductModel>> entry : byStore.entrySet()) {
      StoreModel store = stores.get(entry.getKey());
      List<ProductModel> products = entry.getValue();
      CheckoutRequestDTO.DeliveryType type = choices.getOrDefault(store.getId(), CheckoutRequestDTO.DeliveryType.CARRIER);
      SellerProfileEntity seller = sellers.get(store.getId());
      ShippingOptionDTO shipping = switch (type) {
        case CARRIER -> {
          if (!Boolean.TRUE.equals(seller.getCarrierShippingEnabled())) {
            throw new BusinessRuleException("A loja \"" + store.getName() + "\" não envia por transportadora");
          }
          if (request.shippingServiceId() == null || request.shippingServiceId().isBlank()) {
            throw new FieldValidationException("shippingServiceId", "Escolha o frete");
          }
          yield shippingFor(store, products, quantities, postalCode, request.shippingServiceId());
        }
        case HAND_DELIVERY -> {
          if (!offersHandDelivery(seller, store, address)) {
            throw new BusinessRuleException("A loja \"" + store.getName() + "\" não faz entrega em mãos no seu endereço");
          }
          yield new ShippingOptionDTO(null, "Entrega em mãos", null, BigDecimal.ZERO, null, null);
        }
        case PICKUP -> {
          if (!Boolean.TRUE.equals(seller.getPickupEnabled())) {
            throw new BusinessRuleException("A loja \"" + store.getName() + "\" não oferece retirada");
          }
          yield new ShippingOptionDTO(null, "Retirada na loja", null, BigDecimal.ZERO, null, null);
        }
      };

      OrderModel order = new OrderModel();
      BigDecimal subtotal = BigDecimal.ZERO;
      for (ProductModel product : products) {
        int quantity = quantities.get(product.getId());
        BigDecimal line = product.getPrice().multiply(BigDecimal.valueOf(quantity));
        subtotal = subtotal.add(line);
        OrderItemModel item = new OrderItemModel();
        item.setProduct(product);
        item.setProductNameSnapshot(product.getName());
        item.setProductImage(product.getMainImage());
        item.setQuantity(quantity);
        item.setUnitPrice(product.getPrice());
        item.setTotalPrice(line);
        order.addItem(item);
      }
      BigDecimal shippingCost = shipping.price().setScale(2, RoundingMode.HALF_UP);
      BigDecimal fee = subtotal.multiply(PLATFORM_FEE_RATE).setScale(2, RoundingMode.HALF_UP);
      BigDecimal orderTotal = subtotal.add(shippingCost).add(fee);

      order.setOrderNumber(generateOrderNumber());
      order.setUserId(userId);
      order.setStoreId(store.getId());
      order.setPaymentId(payment.getId());
      order.setSubtotalAmount(subtotal);
      order.setShippingCost(shippingCost);
      order.setMarketplaceFeeAmount(fee);
      order.setStripeFeeAmount(BigDecimal.ZERO);
      order.setTotalAmount(orderTotal);
      order.setSellerNetAmount(subtotal.add(shippingCost));
      order.setPaymentMethod("PIX");
      order.setPaymentStatus("PENDING");
      order.setStatus("PENDING");
      order.setShippingCarrier(shipping.company());
      order.setShippingCarrierName(shipping.name());
      order.setDeliveryType(switch (type) {
        case CARRIER -> "SHIPPING_CARRIER";
        case HAND_DELIVERY -> "HANDSHAKE_LOCAL";
        case PICKUP -> "PICKUP_LOCAL";
      });
      if (type != CheckoutRequestDTO.DeliveryType.CARRIER) order.setHandshakeCode(handshakeCode());
      order.setShippingAddress(buyer.getFullName(), address.getStreet(), address.getNumber(), address.getComplement(),
              address.getNeighborhood(), address.getCity(), address.getState(), postalCode);
      orders.add(order);
      total = total.add(orderTotal);
      fees = fees.add(fee);
    }
    if (total.compareTo(PIX_MIN) < 0) {
      throw new BusinessRuleException("O valor mínimo para pagar com Pix é R$ 0,50");
    }

    orderRepository.saveAll(orders);
    long cents = total.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    PixCharge charge = pix.createPix(cents, payment.getId().toString(), buyer.getEmail(), "checkout-" + payment.getId());

    payment.setAmount(total);
    payment.setPlatformFeeAmount(fees);
    payment.setStripePaymentIntentId(charge.paymentIntentId());
    payment.setPixCopiaECola(charge.copiaECola());
    payment.setPixQrImageUrl(charge.qrImageUrl());
    payment.setExpiresAt(charge.expiresAt() == null ? null : OffsetDateTime.ofInstant(charge.expiresAt(), ZoneOffset.UTC));
    paymentRepository.save(payment);
    log.info("[Checkout] pagamento {} criado: {} pedido(s)", payment.getId(), orders.size());
    return toDto(payment, orders, stores);
  }

  @Transactional(readOnly = true)
  public CheckoutPaymentDTO find(UUID userId, UUID paymentId) {
    PaymentEntity payment = paymentRepository.findByIdAndUserId(paymentId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Pagamento não encontrado"));
    List<OrderModel> orders = orderRepository.findByPaymentIdOrderByOrderNumberAsc(paymentId);
    Map<UUID, StoreModel> stores = new LinkedHashMap<>();
    for (OrderModel order : orders) {
      order.getItems().stream().findFirst().map(i -> i.getProduct().getStore())
              .ifPresent(store -> stores.putIfAbsent(store.getId(), store));
    }
    return toDto(payment, orders, stores);
  }

  /** Formas de entrega de cada loja do carrinho para o endereço do comprador. */
  @Transactional(readOnly = true)
  public List<StoreDeliveryOptionsDTO> deliveryOptions(UUID userId, DeliveryOptionsRequestDTO request) {
    UserAddressEntity address = userAddressRepository.findByIdAndUserProfileId(request.addressId(), userId)
            .orElseThrow(() -> new ResourceNotFoundException("Endereço não encontrado"));
    Map<UUID, StoreModel> stores = new LinkedHashMap<>();
    for (CheckoutRequestDTO.CheckoutItem item : request.items()) {
      productRepository.findById(item.productId()).map(ProductModel::getStore)
              .ifPresent(store -> stores.putIfAbsent(store.getId(), store));
    }
    List<StoreDeliveryOptionsDTO> options = new ArrayList<>();
    for (StoreModel store : stores.values()) {
      SellerProfileEntity seller = store.getSellerProfileId() == null ? null
              : sellerProfileRepository.findById(store.getSellerProfileId()).orElse(null);
      boolean active = seller != null && Boolean.TRUE.equals(seller.getStripeOnboardingCompleted());
      options.add(new StoreDeliveryOptionsDTO(
              store.getId(),
              store.getName(),
              active && Boolean.TRUE.equals(seller.getCarrierShippingEnabled()),
              active && offersHandDelivery(seller, store, address),
              active && Boolean.TRUE.equals(seller.getPickupEnabled()),
              store.getLocation()));
    }
    return options;
  }

  private SellerProfileEntity activeSeller(StoreModel store) {
    return (store.getSellerProfileId() == null ? java.util.Optional.<SellerProfileEntity>empty()
            : sellerProfileRepository.findById(store.getSellerProfileId()))
            .filter(seller -> Boolean.TRUE.equals(seller.getStripeOnboardingCompleted()))
            .orElseThrow(() -> new BusinessRuleException("A loja \"" + store.getName() + "\" ainda não recebe pagamentos"));
  }

  /** Em mãos só quando a loja oferece e o comprador está na mesma cidade/UF da loja. */
  static boolean offersHandDelivery(SellerProfileEntity seller, StoreModel store, UserAddressEntity address) {
    if (seller == null || !Boolean.TRUE.equals(seller.getHandshakeDeliveryEnabled())) return false;
    String location = store.getLocation() == null ? "" : store.getLocation();
    return !location.isBlank() && normalize(location).equals(normalize(address.getCity() + " - " + address.getState()));
  }

  private static String normalize(String value) {
    return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").replaceAll("\\s+", " ").trim().toLowerCase();
  }

  /** 6 dígitos que o comprador mostra ao vendedor na entrega em mãos/retirada. */
  private static String handshakeCode() {
    return String.format("%06d", RANDOM.nextInt(1_000_000));
  }

  /** Cotação só dos itens da loja (origem dela), no serviço escolhido pelo comprador. */
  private ShippingOptionDTO shippingFor(StoreModel store, List<ProductModel> products, Map<UUID, Integer> quantities,
                                        String postalCode, String serviceId) {
    List<ShippingQuoteItemDTO> items = products.stream()
            .map(p -> new ShippingQuoteItemDTO(p.getId(), quantities.get(p.getId())))
            .toList();
    return melhorEnvioService.quote(items, postalCode).stream()
            .filter(option -> serviceId.equals(option.id()) && option.error() == null && option.price() != null)
            .findFirst()
            .orElseThrow(() -> new BusinessRuleException(
                    "O frete escolhido não atende a loja \"" + store.getName() + "\". Escolha outro frete."));
  }

  private static CheckoutPaymentDTO toDto(PaymentEntity payment, List<OrderModel> orders, Map<UUID, StoreModel> stores) {
    return new CheckoutPaymentDTO(
            payment.getId(),
            payment.getStatus(),
            payment.getAmount(),
            payment.getPlatformFeeAmount(),
            payment.getPixCopiaECola(),
            payment.getPixQrImageUrl(),
            payment.getExpiresAt() == null ? null : payment.getExpiresAt().toInstant(),
            orders.stream().map(order -> new CheckoutPaymentDTO.CheckoutOrder(
                    order.getOrderNumber(),
                    order.getStoreId(),
                    stores.containsKey(order.getStoreId()) ? stores.get(order.getStoreId()).getName() : null,
                    order.getSubtotalAmount(),
                    order.getShippingCost(),
                    order.getTotalAmount(),
                    order.getShippingCarrierName())).toList());
  }

  /** Ex.: MBX-2026-7KQ2X9PA. */
  private static String generateOrderNumber() {
    StringBuilder code = new StringBuilder();
    for (int i = 0; i < 8; i++) {
      code.append(ORDER_ALPHABET.charAt(RANDOM.nextInt(ORDER_ALPHABET.length())));
    }
    return "MBX-" + Year.now().getValue() + "-" + code;
  }
}
