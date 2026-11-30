package com.myboxydev.dev.service.storage;

import com.myboxydev.dev.config.SupabaseProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Grava arquivos no Supabase Storage com a service role (só no servidor). Os buckets usados aqui
 * são públicos para leitura, então a URL devolvida é a pública.
 */
@Component
public class SupabaseStorageClient {

  private static final Logger log = LoggerFactory.getLogger(SupabaseStorageClient.class);

  private final RestTemplate restTemplate;
  private final SupabaseProperties properties;

  public SupabaseStorageClient(RestTemplate restTemplate, SupabaseProperties properties) {
    this.restTemplate = restTemplate;
    this.properties = properties;
  }

  /** URL base do projeto Supabase, derivada da URL do Auth ({@code .../auth/v1}). */
  public String projectUrl() {
    return properties.getAuthUrl().replaceFirst("/auth/v1$", "");
  }

  /** URL pública de um objeto de bucket público. */
  public String publicUrl(String bucket, String path) {
    return projectUrl() + "/storage/v1/object/public/" + bucket + "/" + path;
  }

  /** Envia o arquivo e devolve a URL pública. Não sobrescreve objeto existente. */
  public String upload(String bucket, String path, byte[] content, String contentType) {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(properties.getServiceRoleKey());
    headers.set("apikey", properties.getServiceRoleKey());
    headers.setContentType(MediaType.parseMediaType(contentType));
    headers.set("x-upsert", "false");
    headers.setCacheControl("max-age=31536000");
    try {
      restTemplate.exchange(projectUrl() + "/storage/v1/object/" + bucket + "/" + path,
              HttpMethod.POST, new HttpEntity<>(content, headers), String.class);
    } catch (RestClientResponseException e) {
      log.warn("[Storage] upload recusado pelo Supabase: HTTP {}", e.getStatusCode().value());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível salvar a imagem");
    } catch (RestClientException e) {
      log.warn("[Storage] falha de rede no upload: {}", e.getClass().getSimpleName());
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Não foi possível salvar a imagem");
    }
    return publicUrl(bucket, path);
  }
}
