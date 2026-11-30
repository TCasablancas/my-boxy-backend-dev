package com.myboxydev.dev.controllers;

import com.myboxydev.dev.dto.HandshakeRequestDTO;
import com.myboxydev.dev.dto.OrderDTO;
import com.myboxydev.dev.dto.ShipOrderRequestDTO;
import com.myboxydev.dev.service.order.SellerOrderService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Pedidos da loja do vendedor logado. */
@Tag(name = "SellerOrders")
@RestController
@RequestMapping(value = "/api/v1/me/seller/orders", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class SellerOrdersController {
  private final SellerOrderService sellerOrderService;

  @ApiResponse(responseCode = "200", description = "OK")
  @Operation(operationId = "listMySellerOrders", summary = "Pedidos pagos da loja, mais recentes primeiro")
  @ApiResponse(responseCode = "409", description = "Usuário sem loja")
  @GetMapping
  public ResponseEntity<List<OrderDTO>> list(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(sellerOrderService.list(userId(jwt)));
  }

  @ApiResponse(responseCode = "200", description = "OK")
  @Operation(operationId = "shipMySellerOrder", summary = "Marca como enviado pela transportadora (rastreio obrigatório)")
  @ApiResponse(responseCode = "409", description = "Já enviado ou não é transportadora")
  @PostMapping(value = "/{id}/ship", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<OrderDTO> ship(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                       @Valid @RequestBody ShipOrderRequestDTO request) {
    return ResponseEntity.ok(sellerOrderService.ship(userId(jwt), id, request.trackingCode()));
  }

  @ApiResponse(responseCode = "200", description = "OK")
  @Operation(operationId = "dispatchMySellerOrder",
          summary = "Em mãos: saiu para entrega. Retirada: pronto para retirada")
  @ApiResponse(responseCode = "409", description = "Transportadora ou já avisado")
  @PostMapping("/{id}/dispatch")
  public ResponseEntity<OrderDTO> dispatch(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return ResponseEntity.ok(sellerOrderService.dispatch(userId(jwt), id));
  }

  @ApiResponse(responseCode = "200", description = "OK")
  @Operation(operationId = "validateMySellerOrderHandshake", summary = "Confere o código do comprador na entrega/retirada")
  @ApiResponse(responseCode = "400", description = "Código incorreto")
  @ApiResponse(responseCode = "409", description = "Fora da etapa ou bloqueado por tentativas")
  @PostMapping(value = "/{id}/handshake", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<OrderDTO> handshake(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                            @Valid @RequestBody HandshakeRequestDTO request) {
    return ResponseEntity.ok(sellerOrderService.validateHandshake(userId(jwt), id, request.code()));
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
