package com.myboxydev.dev.controllers;

import com.myboxydev.dev.dto.OrderDTO;
import com.myboxydev.dev.service.order.BuyerOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Pedidos do comprador logado. */
@Tag(name = "Orders")
@RestController
@RequestMapping(value = "/api/v1/me/orders", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class OrdersController {
  private final BuyerOrderService buyerOrderService;

  @ApiResponse(responseCode = "200", description = "OK")
  @Operation(operationId = "listMyOrders", summary = "Pedidos pagos do comprador, mais recentes primeiro")
  @GetMapping
  public ResponseEntity<List<OrderDTO>> list(@AuthenticationPrincipal Jwt jwt) {
    return ResponseEntity.ok(buyerOrderService.list(userId(jwt)));
  }

  @ApiResponse(responseCode = "200", description = "OK")
  @Operation(operationId = "getMyOrder", summary = "Detalhe do pedido")
  @ApiResponse(responseCode = "404", description = "Pedido não encontrado")
  @GetMapping("/{id}")
  public ResponseEntity<OrderDTO> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return ResponseEntity.ok(buyerOrderService.get(userId(jwt), id));
  }

  @ApiResponse(responseCode = "200", description = "OK")
  @Operation(operationId = "confirmMyOrderReceipt", summary = "\"Recebi meu pedido\" (transportadora já enviada)")
  @ApiResponse(responseCode = "409", description = "Ainda não enviado ou não é transportadora")
  @PostMapping("/{id}/confirm-receipt")
  public ResponseEntity<OrderDTO> confirmReceipt(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return ResponseEntity.ok(buyerOrderService.confirmReceipt(userId(jwt), id));
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
