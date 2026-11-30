package com.myboxydev.dev.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Foto de produto já salva no Storage. */
public record ProductImageDTO(@Schema(description = "URL pública da imagem") String url) {}
