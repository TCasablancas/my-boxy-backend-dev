package com.myboxydev.dev.repository;

import com.myboxydev.dev.domain.entity.PaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {
  Optional<PaymentEntity> findByIdAndUserId(UUID id, UUID userId);
  Optional<PaymentEntity> findByStripePaymentIntentId(String stripePaymentIntentId);
}
