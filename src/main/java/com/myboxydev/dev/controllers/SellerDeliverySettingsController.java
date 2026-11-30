package com.myboxydev.dev.controllers;

import com.myboxydev.dev.dto.SellerDeliverySettingsDTO;
import com.myboxydev.dev.service.seller.SellerDeliverySettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Entrega local da loja (em mãos, retirada, cidades da região). Exige token e loja. */
@Tag(name = "SellerDelivery")
@RestController
@RequestMapping(value = "/api/v1/me/seller/delivery-settings", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class SellerDeliverySettingsController {
  private final SellerDeliverySettingsService service;

  @Operation(operationId = "getMyDeliverySettings", summary = "Configuração de entrega local da loja")
  @ApiResponse(responseCode = "200", description = "OK")
  @ApiResponse(responseCode = "409", description = "Usuário sem loja")
  @GetMapping
  public ResponseEntity<SellerDeliverySettingsDTO> get(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(service.get(userId(jwt)));
  }

  @Operation(operationId = "updateMyDeliverySettings", summary = "Salva em mãos, retirada e as cidades da região")
  @ApiResponse(responseCode = "200", description = "OK")
  @ApiResponse(responseCode = "400", description = "Cidade ou UF inválida")
  @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<SellerDeliverySettingsDTO> update(@AuthenticationPrincipal Jwt jwt,
                                                          @Valid @RequestBody SellerDeliverySettingsDTO request) {
    return ResponseEntity.ok(service.update(userId(jwt), request));
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
