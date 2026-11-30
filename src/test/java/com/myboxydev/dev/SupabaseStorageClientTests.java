package com.myboxydev.dev;

import com.myboxydev.dev.config.SupabaseProperties;
import com.myboxydev.dev.service.storage.SupabaseStorageClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SupabaseStorageClientTests {
  private MockRestServiceServer server;
  private SupabaseStorageClient client;

  @BeforeEach
  void setUp() {
    RestTemplate restTemplate = new RestTemplate();
    server = MockRestServiceServer.bindTo(restTemplate).build();
    SupabaseProperties properties = new SupabaseProperties();
    properties.setAuthUrl("https://proj.supabase.co/auth/v1");
    properties.setServiceRoleKey("service-key");
    client = new SupabaseStorageClient(restTemplate, properties);
  }

  @Test
  void uploadsWithServiceRoleAndReturnsPublicUrl() {
    server.expect(requestTo("https://proj.supabase.co/storage/v1/object/product-media/s1/a.png"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "Bearer service-key"))
            .andExpect(header("Content-Type", "image/png"))
            .andExpect(header("x-upsert", "false"))
            .andRespond(withSuccess("{\"Key\":\"product-media/s1/a.png\"}", org.springframework.http.MediaType.APPLICATION_JSON));

    String url = client.upload("product-media", "s1/a.png", new byte[]{1}, "image/png");

    assertThat(url).isEqualTo("https://proj.supabase.co/storage/v1/object/public/product-media/s1/a.png");
    server.verify();
  }

  @Test
  void storageErrorBecomes502() {
    server.expect(requestTo("https://proj.supabase.co/storage/v1/object/product-media/s1/a.png"))
            .andRespond(withStatus(HttpStatus.BAD_REQUEST));

    assertThatThrownBy(() -> client.upload("product-media", "s1/a.png", new byte[]{1}, "image/png"))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY));
  }
}
