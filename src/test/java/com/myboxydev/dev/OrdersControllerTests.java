package com.myboxydev.dev;

import com.myboxydev.dev.service.order.BuyerOrderService;
import com.myboxydev.dev.service.order.SellerOrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrdersControllerTests {
  @Autowired private MockMvc mockMvc;
  @MockitoBean private BuyerOrderService buyerOrders;
  @MockitoBean private SellerOrderService sellerOrders;

  @Test
  void ordersRequireLogin() throws Exception {
    mockMvc.perform(get("/api/v1/me/orders")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/api/v1/me/seller/orders")).andExpect(status().isUnauthorized());
  }

  @Test
  void buyerListUsesTokenUser() throws Exception {
    UUID user = UUID.randomUUID();
    when(buyerOrders.list(user)).thenReturn(List.of());
    mockMvc.perform(get("/api/v1/me/orders").with(jwt().jwt(t -> t.subject(user.toString()))))
            .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
    verify(buyerOrders).list(user);
  }

  @Test
  void shipRequiresValidTrackingCode() throws Exception {
    UUID user = UUID.randomUUID();
    UUID order = UUID.randomUUID();
    mockMvc.perform(post("/api/v1/me/seller/orders/" + order + "/ship").with(jwt().jwt(t -> t.subject(user.toString())))
                    .contentType("application/json").content("{\"trackingCode\":\"\"}"))
            .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/v1/me/seller/orders/" + order + "/handshake").with(jwt().jwt(t -> t.subject(user.toString())))
                    .contentType("application/json").content("{\"code\":\"12ab\"}"))
            .andExpect(status().isBadRequest());
    verifyNoInteractions(sellerOrders);

    mockMvc.perform(post("/api/v1/me/seller/orders/" + order + "/ship").with(jwt().jwt(t -> t.subject(user.toString())))
                    .contentType("application/json").content("{\"trackingCode\":\"QB123456789BR\"}"))
            .andExpect(status().isOk());
    verify(sellerOrders).ship(eq(user), eq(order), eq("QB123456789BR"));
  }
}
