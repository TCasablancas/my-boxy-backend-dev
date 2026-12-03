package com.myboxydev.dev;

import com.myboxydev.dev.config.TermsProperties;
import com.myboxydev.dev.domain.entity.UserTermsAcceptanceEntity;
import com.myboxydev.dev.dto.TermsAcceptanceStatusDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.repository.UserTermsAcceptanceRepository;
import com.myboxydev.dev.service.TermsAcceptanceService;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TermsAcceptanceServiceTests {
  private final UserProfileRepository users = mock(UserProfileRepository.class);
  private final UserTermsAcceptanceRepository acceptances = mock(UserTermsAcceptanceRepository.class);
  private final TermsProperties properties = new TermsProperties();
  private final TermsAcceptanceService service = new TermsAcceptanceService(users, acceptances, properties);

  {
    properties.setCurrentVersion("2026-12-02");
  }

  private final UUID userId = UUID.randomUUID();

  @Test
  void acceptWritesTheVersion() {
    when(users.existsById(userId)).thenReturn(true);

    service.accept(userId, " 2026-12-02 ");

    verify(acceptances).accept(userId, "2026-12-02");
  }

  @Test
  void unknownUserIs404AndWritesNothing() {
    when(users.existsById(userId)).thenReturn(false);

    assertThatThrownBy(() -> service.accept(userId, "2026-12-02"))
            .isInstanceOf(ResourceNotFoundException.class);
    verify(acceptances, never()).accept(any(), any());
  }

  @Test
  void outdatedVersionIsRejectedAndWritesNothing() {
    when(users.existsById(userId)).thenReturn(true);

    assertThatThrownBy(() -> service.accept(userId, "2025-01-01"))
            .isInstanceOf(BusinessRuleException.class);
    verify(acceptances, never()).accept(any(), any());
  }

  @Test
  void statusWithoutAcceptanceAsksForIt() {
    when(acceptances.findByUserIdAndTermsVersion(userId, "2026-12-02")).thenReturn(Optional.empty());

    assertThat(service.status(userId)).isEqualTo(new TermsAcceptanceStatusDTO("2026-12-02", false, null));
  }

  @Test
  void statusWithAcceptanceCarriesTheDate() {
    OffsetDateTime acceptedAt = OffsetDateTime.parse("2026-12-03T00:25:49Z");
    UserTermsAcceptanceEntity acceptance = UserTermsAcceptanceEntity.builder()
            .userId(userId).termsVersion("2026-12-02").createdAt(acceptedAt).build();
    when(acceptances.findByUserIdAndTermsVersion(userId, "2026-12-02")).thenReturn(Optional.of(acceptance));

    assertThat(service.status(userId)).isEqualTo(new TermsAcceptanceStatusDTO("2026-12-02", true, acceptedAt));
  }
}
