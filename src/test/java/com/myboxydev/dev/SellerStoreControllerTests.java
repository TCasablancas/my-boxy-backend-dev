package com.myboxydev.dev;

import com.myboxydev.dev.dto.SellerStoreDTO;
import com.myboxydev.dev.dto.StoreSignupRequestDTO;
import com.myboxydev.dev.exception.FieldConflictException;
import com.myboxydev.dev.service.seller.SellerStoreService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
class SellerStoreControllerTests {
  private static final String VALID = """
          {"name":"Ateliê","handle":"atelie","ownershipType":"SOLE_OWNER","curationType":"SELF_MADE",
           "deliveryTypes":["PICKUP"],"returnPeriodDays":7,"acceptedCurationTerms":true}
          """;

  private static final UUID STORE_ID = UUID.randomUUID();

  @Autowired
  private MockMvc mockMvc;

  @MockitoBean
  private SellerStoreService service;

  @Test
  void createReturns201ForTheTokenUser() throws Exception {
    UUID user = UUID.randomUUID();
    when(service.create(eq(user), any(StoreSignupRequestDTO.class)))
            .thenReturn(new SellerStoreDTO(UUID.randomUUID(), STORE_ID, "Ateliê", "atelie", "APPROVED", true, 3, false));

    mockMvc.perform(post("/api/v1/me/seller").with(jwt().jwt(t -> t.subject(user.toString())))
                    .contentType("application/json").content(VALID))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.slug").value("atelie"))
            .andExpect(jsonPath("$.storeId").value(STORE_ID.toString()))
            .andExpect(jsonPath("$.founderNumber").value(3))
            .andExpect(jsonPath("$.isFounder").value(true));
  }

  @Test
  void createRequiresLogin() throws Exception {
    mockMvc.perform(post("/api/v1/me/seller").contentType("application/json").content(VALID))
            .andExpect(status().isUnauthorized());
    verifyNoInteractions(service);
  }

  @Test
  void termsNotAcceptedIs400WithField() throws Exception {
    String body = VALID.replace("\"acceptedCurationTerms\":true", "\"acceptedCurationTerms\":false");
    mockMvc.perform(post("/api/v1/me/seller").with(jwt().jwt(t -> t.subject(UUID.randomUUID().toString())))
                    .contentType("application/json").content(body))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors[0].field").value("acceptedCurationTerms"));
    verifyNoInteractions(service);
  }

  @Test
  void handleConflictIs409WithField() throws Exception {
    UUID user = UUID.randomUUID();
    when(service.create(eq(user), any())).thenThrow(new FieldConflictException("handle", "em uso"));

    mockMvc.perform(post("/api/v1/me/seller").with(jwt().jwt(t -> t.subject(user.toString())))
                    .contentType("application/json").content(VALID))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.fieldErrors[0].field").value("handle"));
  }

  @Test
  void getReturns404WithoutStore() throws Exception {
    UUID user = UUID.randomUUID();
    when(service.find(user)).thenReturn(Optional.empty());

    mockMvc.perform(get("/api/v1/me/seller").with(jwt().jwt(t -> t.subject(user.toString()))))
            .andExpect(status().isNotFound());
  }
}
