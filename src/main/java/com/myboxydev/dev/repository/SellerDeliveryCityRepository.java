package com.myboxydev.dev.repository;

import com.myboxydev.dev.domain.entity.SellerDeliveryCityEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SellerDeliveryCityRepository extends JpaRepository<SellerDeliveryCityEntity, UUID> {
  List<SellerDeliveryCityEntity> findBySellerProfileIdOrderByCityAsc(UUID sellerProfileId);

  void deleteBySellerProfileId(UUID sellerProfileId);
}
