package com.myboxydev.dev.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders", schema = "public")
public class OrderModel {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "order_number", nullable = false, unique = true)
  private String orderNumber;

  @Column(name = "user_id")
  private UUID userId;

  /** Loja do catálogo ({@code stores.id}). */
  @Column(name = "store_id", nullable = false)
  private UUID storeId;

  /** Pagamento que cobre este pedido (um Pix pode cobrir pedidos de várias lojas). */
  @Column(name = "payment_id")
  private UUID paymentId;

  @Column(name = "stripe_charge_id")
  private String stripeChargeId;

  @Column(name = "paid_at")
  private OffsetDateTime paidAt;

  @Column(name = "cancelled_at")
  private OffsetDateTime cancelledAt;

  @Column(name = "shipping_carrier_name")
  private String shippingCarrierName;

  /** {@code SHIPPING_CARRIER}, {@code HANDSHAKE_LOCAL} (em mãos) ou {@code PICKUP_LOCAL} (retirada). */
  @Column(name = "delivery_type", nullable = false)
  private String deliveryType = "SHIPPING_CARRIER";

  /** {@code PREPARING}, {@code SHIPPED}, {@code WAITING_HANDSHAKE}, {@code DELIVERED}, {@code HANDSHAKE_COMPLETED}, {@code CANCELLED}. */
  @Column(name = "shipping_status", nullable = false)
  private String shippingStatus = "PREPARING";

  @Column(name = "shipped_at")
  private OffsetDateTime shippedAt;

  @Column(name = "delivered_at")
  private OffsetDateTime deliveredAt;

  @Column(name = "handshake_code")
  private String handshakeCode;

  @Column(name = "handshake_validated_at")
  private OffsetDateTime handshakeValidatedAt;

  @Column(name = "handshake_attempts", nullable = false)
  private Integer handshakeAttempts = 0;

  @Column(name = "transferred_at")
  private OffsetDateTime transferredAt;

  // Endereço também nas colunas antigas (NOT NULL no banco); preencher com setShippingAddress
  @Column(name = "recipient_name", nullable = false)
  private String recipientName;
  @Column(name = "street", nullable = false)
  private String street;
  @Column(name = "number", nullable = false)
  private String number;
  @Column(name = "complement")
  private String complement;
  @Column(name = "neighborhood", nullable = false)
  private String neighborhood;
  @Column(name = "city", nullable = false)
  private String city;
  @Column(name = "state", nullable = false)
  private String state;
  @Column(name = "postal_code", nullable = false)
  private String postalCode;

  // Campos para Comprador Convidado (Guest Checkout)
  @Column(name = "is_guest", nullable = false)
  private Boolean isGuest = false;

  @Column(name = "guest_email")
  private String guestEmail;

  @Column(name = "guest_full_name")
  private String guestFullName;

  @Column(name = "guest_cpf_encrypted")
  private String guestCpfEncrypted;

  @Column(name = "guest_cpf_hash")
  private String guestCpfHash;

  // Detalhes Financeiros e Repasse
  @Column(name = "subtotal_amount", nullable = false)
  private BigDecimal subtotalAmount;

  @Column(name = "shipping_cost", nullable = false)
  private BigDecimal shippingCost;

  @Column(name = "marketplace_fee_amount", nullable = false)
  private BigDecimal marketplaceFeeAmount;

  @Column(name = "stripe_fee_amount", nullable = false)
  private BigDecimal stripeFeeAmount;

  @Column(name = "total_amount", nullable = false)
  private BigDecimal totalAmount;

  @Column(name = "seller_net_amount", nullable = false)
  private BigDecimal sellerNetAmount;

  // Status do Pedido e Pagamento
  @Column(nullable = false)
  private String status = "PENDING";

  @Column(name = "payment_method", nullable = false)
  private String paymentMethod;

  @Column(name = "payment_status", nullable = false)
  private String paymentStatus = "PENDING";

  @Column(name = "stripe_payment_intent_id")
  private String stripePaymentIntentId;

  @Column(name = "stripe_transfer_id")
  private String stripeTransferId;

  // Dados de Logística e Frete
  @Column(name = "shipping_carrier")
  private String shippingCarrier;

  @Column(name = "tracking_code")
  private String trackingCode;

  @Column(name = "melhor_envio_order_id")
  private String melhorEnvioOrderId;

  // Snapshot do Endereço de Entrega
  @Column(name = "shipping_street", nullable = false)
  private String shippingStreet;

  @Column(name = "shipping_number", nullable = false)
  private String shippingNumber;

  @Column(name = "shipping_complement")
  private String shippingComplement;

  @Column(name = "shipping_neighborhood", nullable = false)
  private String shippingNeighborhood;

  @Column(name = "shipping_city", nullable = false)
  private String shippingCity;

  @Column(name = "shipping_state", nullable = false)
  private String shippingState;

  @Column(name = "shipping_postal_code", nullable = false)
  private String shippingPostalCode;

  @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<OrderItemModel> items = new ArrayList<>();

  @Column(name = "created_at", insertable = false, updatable = false)
  private OffsetDateTime createdAt;

  // Helper method para vincular itens
  public void addItem(OrderItemModel item) {
    items.add(item);
    item.setOrder(this);
  }

  /** Grava o endereço de entrega nos dois grupos de colunas do banco. */
  public void setShippingAddress(String recipient, String street, String number, String complement,
                                 String neighborhood, String city, String state, String postalCode) {
    this.recipientName = recipient;
    this.street = street;
    this.shippingStreet = street;
    this.number = number;
    this.shippingNumber = number;
    this.complement = complement;
    this.shippingComplement = complement;
    this.neighborhood = neighborhood;
    this.shippingNeighborhood = neighborhood;
    this.city = city;
    this.shippingCity = city;
    this.state = state;
    this.shippingState = state;
    this.postalCode = postalCode;
    this.shippingPostalCode = postalCode;
  }

  public String getDeliveryType() { return deliveryType; }
  public void setDeliveryType(String deliveryType) { this.deliveryType = deliveryType; }
  public String getShippingStatus() { return shippingStatus; }
  public void setShippingStatus(String shippingStatus) { this.shippingStatus = shippingStatus; }
  public OffsetDateTime getShippedAt() { return shippedAt; }
  public void setShippedAt(OffsetDateTime shippedAt) { this.shippedAt = shippedAt; }
  public OffsetDateTime getDeliveredAt() { return deliveredAt; }
  public void setDeliveredAt(OffsetDateTime deliveredAt) { this.deliveredAt = deliveredAt; }
  public String getHandshakeCode() { return handshakeCode; }
  public void setHandshakeCode(String handshakeCode) { this.handshakeCode = handshakeCode; }
  public OffsetDateTime getHandshakeValidatedAt() { return handshakeValidatedAt; }
  public void setHandshakeValidatedAt(OffsetDateTime handshakeValidatedAt) { this.handshakeValidatedAt = handshakeValidatedAt; }
  public Integer getHandshakeAttempts() { return handshakeAttempts; }
  public void setHandshakeAttempts(Integer handshakeAttempts) { this.handshakeAttempts = handshakeAttempts; }
  public OffsetDateTime getTransferredAt() { return transferredAt; }
  public void setTransferredAt(OffsetDateTime transferredAt) { this.transferredAt = transferredAt; }

  public UUID getPaymentId() { return paymentId; }
  public void setPaymentId(UUID paymentId) { this.paymentId = paymentId; }
  public String getStripeChargeId() { return stripeChargeId; }
  public void setStripeChargeId(String stripeChargeId) { this.stripeChargeId = stripeChargeId; }
  public OffsetDateTime getPaidAt() { return paidAt; }
  public void setPaidAt(OffsetDateTime paidAt) { this.paidAt = paidAt; }
  public OffsetDateTime getCancelledAt() { return cancelledAt; }
  public void setCancelledAt(OffsetDateTime cancelledAt) { this.cancelledAt = cancelledAt; }
  public String getShippingCarrierName() { return shippingCarrierName; }
  public void setShippingCarrierName(String shippingCarrierName) { this.shippingCarrierName = shippingCarrierName; }
  public String getRecipientName() { return recipientName; }

  // Getters e Setters
  public UUID getId() { return id; }
  public void setId(UUID id) { this.id = id; }

  public String getOrderNumber() { return orderNumber; }
  public void setOrderNumber(String orderNumber) { this.orderNumber = orderNumber; }

  public UUID getUserId() { return userId; }
  public void setUserId(UUID userId) { this.userId = userId; }

  public UUID getStoreId() { return storeId; }
  public void setStoreId(UUID storeId) { this.storeId = storeId; }

  public Boolean getIsGuest() { return isGuest; }
  public void setIsGuest(Boolean isGuest) { this.isGuest = isGuest; }

  public String getGuestEmail() { return guestEmail; }
  public void setGuestEmail(String guestEmail) { this.guestEmail = guestEmail; }

  public String getGuestFullName() { return guestFullName; }
  public void setGuestFullName(String guestFullName) { this.guestFullName = guestFullName; }

  public String getGuestCpfEncrypted() { return guestCpfEncrypted; }
  public void setGuestCpfEncrypted(String guestCpfEncrypted) { this.guestCpfEncrypted = guestCpfEncrypted; }

  public String getGuestCpfHash() { return guestCpfHash; }
  public void setGuestCpfHash(String guestCpfHash) { this.guestCpfHash = guestCpfHash; }

  public BigDecimal getSubtotalAmount() { return subtotalAmount; }
  public void setSubtotalAmount(BigDecimal subtotalAmount) { this.subtotalAmount = subtotalAmount; }

  public BigDecimal getShippingCost() { return shippingCost; }
  public void setShippingCost(BigDecimal shippingCost) { this.shippingCost = shippingCost; }

  public BigDecimal getMarketplaceFeeAmount() { return marketplaceFeeAmount; }
  public void setMarketplaceFeeAmount(BigDecimal marketplaceFeeAmount) { this.marketplaceFeeAmount = marketplaceFeeAmount; }

  public BigDecimal getStripeFeeAmount() { return stripeFeeAmount; }
  public void setStripeFeeAmount(BigDecimal stripeFeeAmount) { this.stripeFeeAmount = stripeFeeAmount; }

  public BigDecimal getTotalAmount() { return totalAmount; }
  public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }

  public BigDecimal getSellerNetAmount() { return sellerNetAmount; }
  public void setSellerNetAmount(BigDecimal sellerNetAmount) { this.sellerNetAmount = sellerNetAmount; }

  public String getStatus() { return status; }
  public void setStatus(String status) { this.status = status; }

  public String getPaymentMethod() { return paymentMethod; }
  public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

  public String getPaymentStatus() { return paymentStatus; }
  public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }

  public String getStripePaymentIntentId() { return stripePaymentIntentId; }
  public void setStripePaymentIntentId(String stripePaymentIntentId) { this.stripePaymentIntentId = stripePaymentIntentId; }

  public String getStripeTransferId() { return stripeTransferId; }
  public void setStripeTransferId(String stripeTransferId) { this.stripeTransferId = stripeTransferId; }

  public String getShippingCarrier() { return shippingCarrier; }
  public void setShippingCarrier(String shippingCarrier) { this.shippingCarrier = shippingCarrier; }

  public String getTrackingCode() { return trackingCode; }
  public void setTrackingCode(String trackingCode) { this.trackingCode = trackingCode; }

  public String getMelhorEnvioOrderId() { return melhorEnvioOrderId; }
  public void setMelhorEnvioOrderId(String melhorEnvioOrderId) { this.melhorEnvioOrderId = melhorEnvioOrderId; }

  public String getShippingStreet() { return shippingStreet; }
  public void setShippingStreet(String shippingStreet) { this.shippingStreet = shippingStreet; }

  public String getShippingNumber() { return shippingNumber; }
  public void setShippingNumber(String shippingNumber) { this.shippingNumber = shippingNumber; }

  public String getShippingComplement() { return shippingComplement; }
  public void setShippingComplement(String shippingComplement) { this.shippingComplement = shippingComplement; }

  public String getShippingNeighborhood() { return shippingNeighborhood; }
  public void setShippingNeighborhood(String shippingNeighborhood) { this.shippingNeighborhood = shippingNeighborhood; }

  public String getShippingCity() { return shippingCity; }
  public void setShippingCity(String shippingCity) { this.shippingCity = shippingCity; }

  public String getShippingState() { return shippingState; }
  public void setShippingState(String shippingState) { this.shippingState = shippingState; }

  public String getShippingPostalCode() { return shippingPostalCode; }
  public void setShippingPostalCode(String shippingPostalCode) { this.shippingPostalCode = shippingPostalCode; }

  public List<OrderItemModel> getItems() { return items; }
  public void setItems(List<OrderItemModel> items) { this.items = items; }

  public OffsetDateTime getCreatedAt() { return createdAt; }
}