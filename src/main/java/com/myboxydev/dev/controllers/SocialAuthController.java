package com.myboxydev.dev.controllers;

import com.myboxydev.dev.dto.AuthResponseDTO;
import com.myboxydev.dev.dto.SocialAuthorizeResponseDTO;
import com.myboxydev.dev.dto.SocialExchangeRequestDTO;
import com.myboxydev.dev.service.SocialAuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/social")
public class SocialAuthController {
  private final SocialAuthService socialAuthService;

  public SocialAuthController(SocialAuthService socialAuthService) {
    this.socialAuthService = socialAuthService;
  }

  @GetMapping("/authorize")
  public ResponseEntity<SocialAuthorizeResponseDTO> authorize(
          @RequestParam("provider") String provider,
          @RequestParam("code_challenge") String codeChallenge) {
    return ResponseEntity.ok(socialAuthService.authorize(provider, codeChallenge));
  }

  @PostMapping("/exchange")
  public ResponseEntity<AuthResponseDTO> exchange(@Valid @RequestBody SocialExchangeRequestDTO request) {
    return ResponseEntity.ok(socialAuthService.exchange(request));
  }
}
