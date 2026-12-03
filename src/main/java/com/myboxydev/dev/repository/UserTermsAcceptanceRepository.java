package com.myboxydev.dev.repository;

import com.myboxydev.dev.domain.entity.UserTermsAcceptanceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserTermsAcceptanceRepository extends JpaRepository<UserTermsAcceptanceEntity, UUID> {
  Optional<UserTermsAcceptanceEntity> findByUserIdAndTermsVersion(UUID userId, String termsVersion);

  @Modifying
  @Query(value = """
          INSERT INTO public.user_terms_acceptances (user_id, terms_version) VALUES (:userId, :termsVersion)
          ON CONFLICT (user_id, terms_version) DO NOTHING
          """, nativeQuery = true)
  int accept(@Param("userId") UUID userId, @Param("termsVersion") String termsVersion);
}
