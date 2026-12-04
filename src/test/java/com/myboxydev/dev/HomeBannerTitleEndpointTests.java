package com.myboxydev.dev;

import com.myboxydev.dev.domain.entity.HomeBannerEntity;
import com.myboxydev.dev.repository.HomeBannerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class HomeBannerTitleEndpointTests {
  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private HomeBannerRepository repository;

  @BeforeEach
  void clean() {
    repository.deleteAll();
  }

  @Test
  void bannerWithTitleAndSubtitleReturnsBoth() throws Exception {
    save("Feito à mão", "Peças únicas de artesãos locais");

    mockMvc.perform(get("/api/home/banners"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Feito à mão"))
            .andExpect(jsonPath("$[0].subtitle").value("Peças únicas de artesãos locais"));
  }

  @Test
  void bannerWithoutTitleReturnsNullInBoth() throws Exception {
    save(null, null);

    mockMvc.perform(get("/api/home/banners"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value(nullValue()))
            .andExpect(jsonPath("$[0].subtitle").value(nullValue()));
  }

  @Test
  void subtitleWithoutTitleBecomesNull() throws Exception {
    save("   ", "Sem título não aparece");

    mockMvc.perform(get("/api/home/banners"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value(nullValue()))
            .andExpect(jsonPath("$[0].subtitle").value(nullValue()));
  }

  @Test
  void blankSubtitleBecomesNull() throws Exception {
    save("Natal", "  ");

    mockMvc.perform(get("/api/home/banners"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].title").value("Natal"))
            .andExpect(jsonPath("$[0].subtitle").value(nullValue()));
  }

  private void save(String title, String subtitle) {
    repository.saveAndFlush(HomeBannerEntity.builder()
            .imageUrl("https://cdn.test/banner.webp")
            .altText("Banner")
            .title(title)
            .subtitle(subtitle)
            .isActive(true)
            .build());
  }
}
