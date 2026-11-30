package com.myboxydev.dev.domain.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Pagamento Pix do comprador; cobre um ou mais pedidos ({@code orders.payment_id}). */
@Entity
@Table(name = "payments", schema = "public")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentEntity {
  public static final String PENDING = "PENDING";
  public static final String PAID = "PAID";
  public static final String FAILED = "FAILED";
  public static final String EXPIRED = "EXPIRED";

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(name = "stripe_payment_intent_id", unique = true)
  private String stripePaymentIntentId;

  @Column(name = "amount", nullable = false, precision = 12, scale = 2)
  private BigDecimal amount;

  @Column(name = "platform_fee_amount", nullable = false, precision = 12, scale = 2)
  private BigDecimal platformFeeAmount;

  @Column(name = "status", nullable = false, length = 20)
  @Builder.Default
  private String status = PENDING;

  @Column(name = "pix_copia_e_cola", columnDefinition = "TEXT")
  private String pixCopiaECola;

  @Column(name = "pix_qr_image_url", columnDefinition = "TEXT")
  private String pixQrImageUrl;

  @Column(name = "expires_at")
  private OffsetDateTime expiresAt;

  @Column(name = "paid_at")
  private OffsetDateTime paidAt;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;
}
