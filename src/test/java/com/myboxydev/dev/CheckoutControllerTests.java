package com.myboxydev.dev;

import com.myboxydev.dev.dto.CheckoutPaymentDTO;
import com.myboxydev.dev.dto.CheckoutRequestDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.service.payment.CheckoutService;
import com.myboxydev.dev.service.payment.PaymentWebhookService;
import com.myboxydev.dev.service.payment.PixPaymentGateway.InvalidWebhookException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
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
class CheckoutControllerTests {
  private static final String BODY = """
          {"addressId":"%s","shippingServiceId":"1","items":[{"productId":"%s","quantity":1}]}
          """.formatted(UUID.randomUUID(), UUID.randomUUID());

  @Autowired private MockMvc mockMvc;
  @MockitoBean private CheckoutService checkoutService;
  @MockitoBean private PaymentWebhookService webhookService;

  @Test
  void createReturns201WithPix() throws Exception {
    UUID user = UUID.randomUUID();
    UUID payment = UUID.randomUUID();
    when(checkoutService.create(eq(user), any(CheckoutRequestDTO.class))).thenReturn(new CheckoutPaymentDTO(
            payment, "PENDING", new BigDecimal("50.90"), new BigDecimal("0.90"), "000201", "https://qr", null, List.of()));

    mockMvc.perform(post("/api/v1/me/checkout").with(jwt().jwt(t -> t.subject(user.toString())))
                    .contentType("application/json").content(BODY))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.paymentId").value(payment.toString()))
            .andExpect(jsonPath("$.pixCopiaECola").value("000201"));
  }

  @Test
  void createRequiresLoginAndValidBody() throws Exception {
    mockMvc.perform(post("/api/v1/me/checkout").contentType("application/json").content(BODY))
            .andExpect(status().isUnauthorized());
    mockMvc.perform(post("/api/v1/me/checkout").with(jwt().jwt(t -> t.subject(UUID.randomUUID().toString())))
                    .contentType("application/json").content(BODY.replace("\"quantity\":1", "\"quantity\":0")))
            .andExpect(status().isBadRequest());
    verifyNoInteractions(checkoutService);
  }

  @Test
  void storeWithoutPaymentsIs409() throws Exception {
    UUID user = UUID.randomUUID();
    when(checkoutService.create(eq(user), any())).thenThrow(new BusinessRuleException("A loja ainda não recebe pagamentos"));
    mockMvc.perform(post("/api/v1/me/checkout").with(jwt().jwt(t -> t.subject(user.toString())))
                    .contentType("application/json").content(BODY))
            .andExpect(status().isConflict());
  }

  @Test
  void paymentStatusUsesTheTokenUser() throws Exception {
    UUID user = UUID.randomUUID();
    UUID payment = UUID.randomUUID();
    when(checkoutService.find(user, payment)).thenReturn(new CheckoutPaymentDTO(
            payment, "PAID", BigDecimal.TEN, BigDecimal.ONE, null, null, null, List.of()));
    mockMvc.perform(get("/api/v1/me/payments/" + payment).with(jwt().jwt(t -> t.subject(user.toString()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PAID"));
  }

  @Test
  void webhookIsPublicAndRejectsBadSignature() throws Exception {
    mockMvc.perform(post("/api/stripe/webhooks/payments").header("Stripe-Signature", "t=1,v1=a")
                    .contentType("application/json").content("{\"id\":\"evt\"}"))
            .andExpect(status().isOk());
    verify(webhookService).handle("{\"id\":\"evt\"}", "t=1,v1=a");

    doThrow(new InvalidWebhookException("x")).when(webhookService).handle("bad", "sig");
    mockMvc.perform(post("/api/stripe/webhooks/payments").header("Stripe-Signature", "sig")
                    .contentType("application/json").content("bad"))
            .andExpect(status().isBadRequest());
  }
}
