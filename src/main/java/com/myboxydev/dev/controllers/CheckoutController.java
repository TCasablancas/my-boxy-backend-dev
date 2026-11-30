package com.myboxydev.dev.controllers;

import com.myboxydev.dev.dto.CheckoutPaymentDTO;
import com.myboxydev.dev.dto.CheckoutRequestDTO;
import com.myboxydev.dev.dto.DeliveryOptionsRequestDTO;
import com.myboxydev.dev.dto.StoreDeliveryOptionsDTO;
import com.myboxydev.dev.service.payment.CheckoutService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Checkout do carrinho com Pix. Exige token. */
@Tag(name = "Checkout")
@RestController
@RequestMapping(value = "/api/v1/me", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class CheckoutController {
  private final CheckoutService checkoutService;

  @Operation(operationId = "createCheckout", summary = "Cria os pedidos (um por loja) e o Pix do total")
  @ApiResponse(responseCode = "201", description = "Pix gerado; o app mostra o QR e consulta o pagamento")
  @ApiResponse(responseCode = "400", description = "Item inválido ou sem estoque")
  @ApiResponse(responseCode = "404", description = "Endereço não encontrado")
  @ApiResponse(responseCode = "409", description = "Loja sem recebimentos ativos ou frete indisponível")
  @PostMapping(value = "/checkout", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<CheckoutPaymentDTO> create(@AuthenticationPrincipal Jwt jwt,
                                                   @Valid @RequestBody CheckoutRequestDTO request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(checkoutService.create(userId(jwt), request));
  }

  @ApiResponse(responseCode = "200", description = "OK")
  @Operation(operationId = "getCheckoutDeliveryOptions",
          summary = "Formas de entrega de cada loja do carrinho (transportadora, em mãos, retirada)")
  @ApiResponse(responseCode = "404", description = "Endereço não encontrado")
  @PostMapping(value = "/checkout/delivery-options", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<List<StoreDeliveryOptionsDTO>> deliveryOptions(@AuthenticationPrincipal Jwt jwt,
                                                                      @Valid @RequestBody DeliveryOptionsRequestDTO request) {
    return ResponseEntity.ok(checkoutService.deliveryOptions(userId(jwt), request));
  }

  @Operation(operationId = "getMyPayment", summary = "Situação do pagamento Pix")
  @ApiResponse(responseCode = "200", description = "Pagamento e pedidos")
  @ApiResponse(responseCode = "404", description = "Pagamento não encontrado")
  @GetMapping("/payments/{id}")
  public ResponseEntity<CheckoutPaymentDTO> payment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
    return ResponseEntity.ok(checkoutService.find(userId(jwt), id));
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
