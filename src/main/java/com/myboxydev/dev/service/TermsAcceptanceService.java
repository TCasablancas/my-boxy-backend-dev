package com.myboxydev.dev.service;

import com.myboxydev.dev.config.TermsProperties;
import com.myboxydev.dev.dto.TermsAcceptanceStatusDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.exception.ResourceNotFoundException;
import com.myboxydev.dev.repository.UserProfileRepository;
import com.myboxydev.dev.repository.UserTermsAcceptanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TermsAcceptanceService {
  private final UserProfileRepository userProfileRepository;
  private final UserTermsAcceptanceRepository termsAcceptanceRepository;
  private final TermsProperties termsProperties;

  @Transactional(readOnly = true)
  public TermsAcceptanceStatusDTO status(UUID userId) {
    String current = termsProperties.getCurrentVersion();
    return termsAcceptanceRepository.findByUserIdAndTermsVersion(userId, current)
            .map(acceptance -> new TermsAcceptanceStatusDTO(current, true, acceptance.getCreatedAt()))
            .orElseGet(() -> new TermsAcceptanceStatusDTO(current, false, null));
  }

  @Transactional
  public void accept(UUID userId, String termsVersion) {
    String version = termsVersion.trim();
    if (!version.equals(termsProperties.getCurrentVersion())) {
      throw new BusinessRuleException("Versão dos termos desatualizada");
    }
    if (!userProfileRepository.existsById(userId)) {
      throw new ResourceNotFoundException("Usuário não encontrado");
    }
    termsAcceptanceRepository.accept(userId, version);
  }
}
