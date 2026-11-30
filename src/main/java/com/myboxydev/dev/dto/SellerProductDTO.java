package com.myboxydev.dev.dto;

import java.util.UUID;

/** Produto criado pelo vendedor. Detalhes completos em GET /api/products/{id}. */
public record SellerProductDTO(UUID id, String name, UUID storeId) {}
