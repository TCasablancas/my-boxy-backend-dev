package com.myboxydev.dev.repository;

import com.myboxydev.dev.domain.entity.StripeEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StripeEventRepository extends JpaRepository<StripeEventEntity, String> {
}
