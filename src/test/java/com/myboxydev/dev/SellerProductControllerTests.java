package com.myboxydev.dev;

import com.myboxydev.dev.dto.ProductCreateRequestDTO;
import com.myboxydev.dev.dto.ProductImageDTO;
import com.myboxydev.dev.dto.SellerProductDTO;
import com.myboxydev.dev.service.seller.SellerProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SellerProductControllerTests {
  private static final String VALID = """
          {"name":"Vela","subcategoryId":"%s","price":59.9,"imageUrls":["https://x/a.jpg"],
           "weightGrams":300,"widthCm":10,"heightCm":10,"lengthCm":10,"saleType":"READY_TO_SHIP","stockQuantity":3}
          """.formatted(UUID.randomUUID());

  @Autowired private MockMvc mockMvc;
  @MockitoBean private SellerProductService service;

  @Test
  void uploadSendsBytesForTheTokenUser() throws Exception {
    UUID user = UUID.randomUUID();
    byte[] bytes = {1, 2, 3};
    when(service.uploadImage(eq(user), eq(bytes))).thenReturn(new ProductImageDTO("https://x/p.png"));

    mockMvc.perform(multipart("/api/v1/me/seller/products/images")
                    .file(new MockMultipartFile("file", "p.png", "image/png", bytes))
                    .with(jwt().jwt(t -> t.subject(user.toString()))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.url").value("https://x/p.png"));
  }

  @Test
  void uploadWithoutFileIs400AndWithoutTokenIs401() throws Exception {
    mockMvc.perform(multipart("/api/v1/me/seller/products/images")
                    .with(jwt().jwt(t -> t.subject(UUID.randomUUID().toString()))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors[0].field").value("file"));
    mockMvc.perform(multipart("/api/v1/me/seller/products/images")
                    .file(new MockMultipartFile("file", "p.png", "image/png", new byte[]{1})))
            .andExpect(status().isUnauthorized());
    verifyNoInteractions(service);
  }

  @Test
  void createReturns201() throws Exception {
    UUID user = UUID.randomUUID();
    UUID product = UUID.randomUUID();
    when(service.create(eq(user), any(ProductCreateRequestDTO.class)))
            .thenReturn(new SellerProductDTO(product, "Vela", UUID.randomUUID()));

    mockMvc.perform(post("/api/v1/me/seller/products").with(jwt().jwt(t -> t.subject(user.toString())))
                    .contentType("application/json").content(VALID))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").value(product.toString()));
  }

  @Test
  void createWithoutPhotosIs400() throws Exception {
    String body = VALID.replace("\"imageUrls\":[\"https://x/a.jpg\"]", "\"imageUrls\":[]");
    mockMvc.perform(post("/api/v1/me/seller/products").with(jwt().jwt(t -> t.subject(UUID.randomUUID().toString())))
                    .contentType("application/json").content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors[0].field").value("imageUrls"));
    verifyNoInteractions(service);
  }
}
