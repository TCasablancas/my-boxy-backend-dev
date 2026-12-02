package com.myboxydev.dev.service;

import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.repository.UserTermsAcceptanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Aceite dos Termos de Uso e da Política de Privacidade pelo usuário logado. */
@Service
@RequiredArgsConstructor
public class TermsAcceptanceService {
  private final UserProfileRepository userProfileRepository;
  private final UserTermsAcceptanceRepository termsAcceptanceRepository;

  /** Idempotente: a mesma versão aceita de novo mantém a data do primeiro aceite. */
  @Transactional
  public void accept(UUID userId, String termsVersion) {
    if (!userProfileRepository.existsById(userId)) {
      throw new ResourceNotFoundException("Usuário não encontrado");
    }
    termsAcceptanceRepository.accept(userId, termsVersion.trim());
  }
}
