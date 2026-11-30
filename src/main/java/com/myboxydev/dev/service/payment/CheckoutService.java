package com.myboxydev.dev.service.payment;

import com.myboxydev.dev.domain.entity.PaymentEntity;
import com.myboxydev.dev.domain.entity.SellerProfileEntity;
import com.myboxydev.dev.domain.entity.UserAddressEntity;
import com.myboxydev.dev.domain.entity.UserProfileEntity;
import com.myboxydev.dev.dto.CheckoutPaymentDTO;
import com.myboxydev.dev.dto.CheckoutRequestDTO;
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
    for (StoreModel store : stores.values()) {
      if (!canReceive(store)) {
        throw new BusinessRuleException("A loja \"" + store.getName() + "\" ainda não recebe pagamentos");
      }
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
      ShippingOptionDTO shipping = shippingFor(store, products, quantities, postalCode, request.shippingServiceId());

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

  private boolean canReceive(StoreModel store) {
    if (store.getSellerProfileId() == null) return false;
    return sellerProfileRepository.findById(store.getSellerProfileId())
            .map(SellerProfileEntity::getStripeOnboardingCompleted)
            .map(Boolean.TRUE::equals)
            .orElse(false);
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
