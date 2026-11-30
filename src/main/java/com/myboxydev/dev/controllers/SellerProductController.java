package com.myboxydev.dev.controllers;

import com.myboxydev.dev.dto.ProductCreateRequestDTO;
import com.myboxydev.dev.dto.ProductImageDTO;
import com.myboxydev.dev.dto.SellerProductDTO;
import com.myboxydev.dev.exception.FieldValidationException;
import com.myboxydev.dev.service.seller.SellerProductService;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/** Produtos da loja do usuário logado. Exige token e loja cadastrada. */
@Tag(name = "SellerProducts")
@RestController
@RequestMapping(value = "/api/v1/me/seller/products", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class SellerProductController {
  private final SellerProductService sellerProductService;

  @Operation(operationId = "uploadMyProductImage", summary = "Envia uma foto de produto (JPG, PNG ou WEBP, até 5 MB)")
  @ApiResponse(responseCode = "201", description = "Foto salva; usar a URL em createMyProduct")
  @ApiResponse(responseCode = "400", description = "Arquivo vazio, grande demais ou de outro tipo")
  @ApiResponse(responseCode = "409", description = "Usuário sem loja")
  @PostMapping(value = "/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<ProductImageDTO> uploadImage(@AuthenticationPrincipal Jwt jwt,
                                                     @RequestPart("file") MultipartFile file) {
    byte[] content;
    try {
      content = file.getBytes();
    } catch (IOException e) {
      throw new FieldValidationException("file", "Não foi possível ler a imagem");
    }
    return ResponseEntity.status(HttpStatus.CREATED).body(sellerProductService.uploadImage(userId(jwt), content));
  }

  @Operation(operationId = "createMyProduct", summary = "Cadastra um produto na loja do usuário logado")
  @ApiResponse(responseCode = "201", description = "Produto criado")
  @ApiResponse(responseCode = "400", description = "Campo inválido (fieldErrors indica qual)")
  @ApiResponse(responseCode = "409", description = "Usuário sem loja")
  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<SellerProductDTO> create(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody ProductCreateRequestDTO request) {
    return ResponseEntity.status(HttpStatus.CREATED).body(sellerProductService.create(userId(jwt), request));
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
