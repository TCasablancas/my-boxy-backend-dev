package com.myboxydev.dev;

import com.myboxydev.dev.dto.ShippingOptionDTO;
import com.myboxydev.dev.service.MelhorEnvioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ShippingControllerTests {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private MelhorEnvioService melhorEnvioService;

  @Test
  void quoteIsPublicAndReturnsOrderOptions() throws Exception {
    UUID productId = UUID.randomUUID();
    when(melhorEnvioService.quote(any(), eq("11010-000"))).thenReturn(List.of(
            new ShippingOptionDTO("1", "PAC", "Correios", new BigDecimal("25.90"), 7, null)));

    mockMvc.perform(post("/api/shipping/quote")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"postalCode\":\"11010-000\",\"items\":[{\"productId\":\"" + productId + "\",\"quantity\":2}]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].name").value("PAC"))
            .andExpect(jsonPath("$[0].price").value(25.90))
            .andExpect(jsonPath("$[0].deliveryDays").value(7));
  }

  @Test
  void quoteValidatesBody() throws Exception {
    mockMvc.perform(post("/api/shipping/quote")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"postalCode\":\"11010-000\",\"items\":[{\"productId\":\"" + UUID.randomUUID() + "\",\"quantity\":0}]}"))
            .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/shipping/quote")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"postalCode\":\"11010-000\",\"items\":[]}"))
            .andExpect(status().isBadRequest());

    verifyNoInteractions(melhorEnvioService);
  }
}
