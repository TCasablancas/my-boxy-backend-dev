package com.myboxydev.dev.domain.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "seller_profiles", schema = "public")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SellerProfileEntity {
  @Id
  @GeneratedValue(strategy = GenerationType.AUTO)
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false, unique = true)
  private UserProfileEntity userProfile;

  @Column(name = "store_name", nullable = false, length = 100)
  private String storeName;

  @Column(name = "slug", nullable = false, unique = true, length = 120)
  private String slug;

  @Column(name = "bio", columnDefinition = "TEXT")
  private String bio;

  @Column(name = "logo_url", columnDefinition = "TEXT")
  private String logoUrl;

  @Column(name = "banner_url", columnDefinition = "TEXT")
  private String bannerUrl;

  @Column(name = "is_founder", nullable = false)
  @Builder.Default
  private Boolean isFounder = false;

  @Column(name = "stripe_account_id", unique = true, length = 100)
  private String stripeAccountId;

  @Column(name = "stripe_onboarding_completed", nullable = false)
  @Builder.Default
  private Boolean stripeOnboardingCompleted = false;

  @Column(name = "pickup_enabled", nullable = false)
  @Builder.Default
  private Boolean pickupEnabled = false;

  @Column(name = "handshake_delivery_enabled", nullable = false)
  @Builder.Default
  private Boolean handshakeDeliveryEnabled = false;

  @Column(name = "carrier_shipping_enabled", nullable = false)
  @Builder.Default
  private Boolean carrierShippingEnabled = true;

  /** {@code SOLE_OWNER} ou {@code PARTNER}. */
  @Column(name = "ownership_type", length = 20)
  private String ownershipType;

  /** Origem dos produtos: {@code SELF_MADE}, {@code PARTNER_PRODUCTION}, {@code PARTNER_RESALE}, {@code CRAFT_SUPPLIES}. */
  @Column(name = "curation_type", length = 30)
  private String curationType;

  @Column(name = "return_period_days", nullable = false)
  @Builder.Default
  private Integer returnPeriodDays = 7;

  @Column(name = "care_instructions", columnDefinition = "TEXT")
  private String careInstructions;

  @Column(name = "curation_terms_accepted_at")
  private OffsetDateTime curationTermsAcceptedAt;

  /** Posição entre os 100 fundadores; nulo depois do 100º. */
  @Column(name = "founder_number", unique = true)
  private Integer founderNumber;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private OffsetDateTime createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private OffsetDateTime updatedAt;
}
