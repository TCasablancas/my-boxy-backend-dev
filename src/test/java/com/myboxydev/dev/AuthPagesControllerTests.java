package com.myboxydev.dev;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthPagesControllerTests {
  @Autowired
  private MockMvc mockMvc;

  @Test
  void emailConfirmedIsPublicAndForwardsToThePage() throws Exception {
    mockMvc.perform(get("/auth/email-confirmed"))
            .andExpect(status().isOk())
            .andExpect(forwardedUrl("/auth/email-confirmed.html"));
  }

  @Test
  void pageAndAssetsArePublic() throws Exception {
    mockMvc.perform(get("/auth/email-confirmed.html"))
            .andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("E-mail confirmado!")));
    mockMvc.perform(get("/auth/mb-logo.svg")).andExpect(status().isOk());
  }

  @Test
  void otherPathsStayProtected() throws Exception {
    mockMvc.perform(get("/api/user_profiles/me/terms-acceptance"))
            .andExpect(status().isUnauthorized());
  }
}
