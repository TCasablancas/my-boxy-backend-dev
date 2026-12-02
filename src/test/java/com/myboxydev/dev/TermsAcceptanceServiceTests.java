package com.myboxydev.dev;

import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.repository.UserTermsAcceptanceRepository;
import com.myboxydev.dev.service.TermsAcceptanceService;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TermsAcceptanceServiceTests {
  private final UserProfileRepository users = mock(UserProfileRepository.class);
  private final UserTermsAcceptanceRepository acceptances = mock(UserTermsAcceptanceRepository.class);
  private final TermsAcceptanceService service = new TermsAcceptanceService(users, acceptances);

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
}
