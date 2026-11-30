package com.myboxydev.dev;

import com.myboxydev.dev.dto.StripeConnectStatusDTO;
import com.myboxydev.dev.dto.StripeLinkDTO;
import com.myboxydev.dev.exception.BusinessRuleException;
import com.myboxydev.dev.service.stripe.StripeConnectGateway.InvalidWebhookException;
import com.myboxydev.dev.service.stripe.StripeConnectService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SellerStripeControllerTests {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private StripeConnectService service;

  @Test
  void statusUsesTheTokenUserAndRequiresLogin() throws Exception {
    UUID user = UUID.randomUUID();
    when(service.status(user)).thenReturn(new StripeConnectStatusDTO("ACTIVE", true, true, true, 0));

    mockMvc.perform(get("/api/v1/me/seller/stripe/status").with(jwt().jwt(t -> t.subject(user.toString()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.transfersActive").value(true));
    mockMvc.perform(get("/api/v1/me/seller/stripe/status")).andExpect(status().isUnauthorized());
  }

  @Test
  void onboardingWithoutStoreIs409() throws Exception {
    UUID user = UUID.randomUUID();
    when(service.onboardingLink(user)).thenThrow(new BusinessRuleException("Cadastre sua loja"));

    mockMvc.perform(post("/api/v1/me/seller/stripe/onboarding-link").with(jwt().jwt(t -> t.subject(user.toString()))))
            .andExpect(status().isConflict());
  }

  @Test
  void onboardingReturnsLink() throws Exception {
    UUID user = UUID.randomUUID();
    when(service.onboardingLink(user)).thenReturn(new StripeLinkDTO("https://connect.stripe.com/setup/x", null));

    mockMvc.perform(post("/api/v1/me/seller/stripe/onboarding-link").with(jwt().jwt(t -> t.subject(user.toString()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.url").value("https://connect.stripe.com/setup/x"));
  }

  @Test
  void webhookIsPublicAndPassesRawBodyAndSignature() throws Exception {
    mockMvc.perform(post("/api/stripe/webhooks/connect")
                    .header("Stripe-Signature", "t=1,v1=abc")
                    .contentType("application/json")
                    .content("{\"id\":\"evt_1\"}"))
            .andExpect(status().isOk());
    verify(service).handleWebhook("{\"id\":\"evt_1\"}", "t=1,v1=abc");
  }

  @Test
  void webhookWithBadSignatureIs400() throws Exception {
    doThrow(new InvalidWebhookException("x")).when(service).handleWebhook(any(), eq("bad"));

    mockMvc.perform(post("/api/stripe/webhooks/connect").header("Stripe-Signature", "bad").content("{}"))
            .andExpect(status().isBadRequest());
  }

  @Test
  void returnAndRefreshPagesArePublicHtml() throws Exception {
    mockMvc.perform(get("/stripe/connect/return"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith("text/html"));
    mockMvc.perform(get("/stripe/connect/refresh")).andExpect(status().isOk());
  }
}
