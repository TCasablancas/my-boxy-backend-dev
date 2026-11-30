package com.myboxydev.dev.repository;

import com.myboxydev.dev.model.OrderModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrderRepository extends JpaRepository<OrderModel, UUID>, JpaSpecificationExecutor<OrderModel> {

  Optional<OrderModel> findByOrderNumber(String orderNumber);

  Optional<OrderModel> findByStripePaymentIntentId(String stripePaymentIntentId);

  List<OrderModel> findByUserIdOrderByCreatedAtDesc(UUID userId);

  List<OrderModel> findByGuestEmailOrderByCreatedAtDesc(String guestEmail);

  List<OrderModel> findByStoreIdOrderByCreatedAtDesc(UUID storeId);

  List<OrderModel> findByPaymentIdOrderByOrderNumberAsc(UUID paymentId);

  List<OrderModel> findByUserIdAndStatusInOrderByCreatedAtDesc(UUID userId, Collection<String> statuses);

  Optional<OrderModel> findByIdAndUserId(UUID id, UUID userId);

  List<OrderModel> findByStoreIdAndStatusInOrderByCreatedAtDesc(UUID storeId, Collection<String> statuses);

  Optional<OrderModel> findByIdAndStoreId(UUID id, UUID storeId);

  /** Recebidos antes de [cutoff] e ainda sem repasse. */
  List<OrderModel> findByStatusAndStripeTransferIdIsNullAndDeliveredAtBefore(String status, OffsetDateTime cutoff);
}