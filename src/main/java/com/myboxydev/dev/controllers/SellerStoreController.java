package com.myboxydev.dev.controllers;

import com.myboxydev.dev.dto.SellerStoreDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO;
import com.myboxydev.dev.service.seller.SellerStoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Loja do usuário logado. Exige token. */
@Tag(name = "SellerStore")
@RestController
@RequestMapping(value = "/api/v1/me/seller", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class SellerStoreController {
  private final SellerStoreService sellerStoreService;

  @Operation(operationId = "createMyStore", summary = "Cadastra a loja do usuário logado")
  @ApiResponse(responseCode = "201", description = "Loja criada; usuário passa a ser vendedor")
  @ApiResponse(responseCode = "400", description = "Campo inválido (fieldErrors indica qual)")
  @ApiResponse(responseCode = "409", description = "Usuário já tem loja ou endereço (handle) em uso")
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<SellerStoreDTO> create(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody StoreSignupRequestDTO request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(sellerStoreService.create(userId(jwt), request));
  }

  @Operation(operationId = "getMyStore", summary = "Loja do usuário logado")
  @ApiResponse(responseCode = "200", description = "Loja do usuário")
  @ApiResponse(responseCode = "404", description = "Usuário sem loja")
  @GetMapping
  public ResponseEntity<SellerStoreDTO> get(@AuthenticationPrincipal Jwt jwt) {
    return sellerStoreService.find(userId(jwt))
            .map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
