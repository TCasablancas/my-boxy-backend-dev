package com.myboxydev.dev;

import com.myboxydev.dev.dto.AuthResponseDTO;
import com.myboxydev.dev.dto.SocialAuthorizeResponseDTO;
import com.myboxydev.dev.dto.SocialExchangeRequestDTO;
import com.myboxydev.dev.service.SocialAuthService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SocialAuthControllerTests {
  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private SocialAuthService socialAuthService;

  @Test
  void authorizeIsPublic() throws Exception {
    when(socialAuthService.authorize("google", "c".repeat(43)))
            .thenReturn(new SocialAuthorizeResponseDTO("https://example.test/authorize"));

    mockMvc.perform(get("/api/auth/social/authorize")
                    .param("provider", "google")
                    .param("code_challenge", "c".repeat(43)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.url").value("https://example.test/authorize"));
  }

  @Test
  void exchangeIsPublicAndReadsSnakeCase() throws Exception {
    UUID userId = UUID.randomUUID();
    when(socialAuthService.exchange(new SocialExchangeRequestDTO("code-1", "v".repeat(64), "2026-12-02")))
            .thenReturn(new AuthResponseDTO("a", "r", userId, "ana@gmail.com", "ana", "Ana", false));

    mockMvc.perform(post("/api/auth/social/exchange")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"auth_code\":\"code-1\",\"code_verifier\":\"" + "v".repeat(64)
                            + "\",\"terms_version\":\"2026-12-02\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").value("a"))
            .andExpect(jsonPath("$.alias").value("ana"));
  }

  @Test
  void exchangeRejectsShortVerifier() throws Exception {
    mockMvc.perform(post("/api/auth/social/exchange")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"auth_code\":\"code-1\",\"code_verifier\":\"curto\"}"))
            .andExpect(status().isBadRequest());
    verify(socialAuthService, never()).exchange(any());
  }
}
