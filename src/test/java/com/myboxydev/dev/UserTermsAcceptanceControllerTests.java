package com.myboxydev.dev;

import com.myboxydev.dev.dto.TermsAcceptanceStatusDTO;
import com.myboxydev.dev.service.TermsAcceptanceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserTermsAcceptanceControllerTests {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private TermsAcceptanceService termsAcceptanceService;

  private final UUID userId = UUID.randomUUID();

  @Test
  void requiresToken() throws Exception {
    mockMvc.perform(post("/api/user_profiles/me/terms-acceptance")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"termsVersion\":\"2026-12-02\"}"))
            .andExpect(status().isUnauthorized());
  }

  @Test
  void acceptUsesTokenSubject() throws Exception {
    mockMvc.perform(post("/api/user_profiles/me/terms-acceptance")
                    .with(jwt().jwt(token -> token.subject(userId.toString())))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"termsVersion\":\"2026-12-02\"}"))
            .andExpect(status().isNoContent());

    verify(termsAcceptanceService).accept(userId, "2026-12-02");
  }

  @Test
  void blankVersionIs400() throws Exception {
    mockMvc.perform(post("/api/user_profiles/me/terms-acceptance")
                    .with(jwt().jwt(token -> token.subject(userId.toString())))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"termsVersion\":\" \"}"))
            .andExpect(status().isBadRequest());

    verify(termsAcceptanceService, never()).accept(any(), any());
  }

  @Test
  void statusUsesTokenSubject() throws Exception {
    when(termsAcceptanceService.status(userId)).thenReturn(new TermsAcceptanceStatusDTO("2026-12-02", false, null));

    mockMvc.perform(get("/api/user_profiles/me/terms-acceptance")
                    .with(jwt().jwt(token -> token.subject(userId.toString()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currentVersion").value("2026-12-02"))
            .andExpect(jsonPath("$.accepted").value(false));
  }
}
