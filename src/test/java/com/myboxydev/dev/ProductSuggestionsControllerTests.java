package com.myboxydev.dev;

import com.myboxydev.dev.model.CategoryModel;
import com.myboxydev.dev.model.ProductModel;
import com.myboxydev.dev.model.StoreModel;
import com.myboxydev.dev.model.SubcategoryModel;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Roda as queries de verdade no H2 (modo PostgreSQL), sem token.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ProductSuggestionsControllerTests {
  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private EntityManager em;

  private StoreModel store;
  private CategoryModel decoracao;
  private SubcategoryModel vasos;
  private ProductModel vasoAzul;

  @BeforeEach
  void seed() {
    decoracao = category("Decoração", "decoracao");
    vasos = subcategory(decoracao, "Vasos", "vasos");
    store = new StoreModel();
    store.setName("Ateliê");
    store.setLocation("Santos");
    store.setImage("https://cdn.test/loja.webp");
    store.setRating(BigDecimal.ONE);
    em.persist(store);

    vasoAzul = product("Vaso azul");
    product("Vaso azul");
    product("vasos");
    product("Mini vaso");
    product("Kit vaso");
    product("Caneca");
    em.flush();
  }

  @Test
  void prefixMatchesComeBeforeContainsWithoutDuplicates() throws Exception {
    mockMvc.perform(get("/api/products/suggestions").param("q", "VASO"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", contains("Vaso azul", "Vasos", "Kit vaso", "Mini vaso")));
  }

  @Test
  void includesSubcategoryAndCategoryNames() throws Exception {
    mockMvc.perform(get("/api/products/suggestions").param("q", "decor"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", contains("Decoração")));
  }

  @Test
  void shortOrMissingQueryReturnsEmptyList() throws Exception {
    mockMvc.perform(get("/api/products/suggestions"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    mockMvc.perform(get("/api/products/suggestions").param("q", ""))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    mockMvc.perform(get("/api/products/suggestions").param("q", "  v  "))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
  }

  @Test
  void likeWildcardsInQueryAreLiteral() throws Exception {
    mockMvc.perform(get("/api/products/suggestions").param("q", "%%"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    mockMvc.perform(get("/api/products/suggestions").param("q", "__"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
  }

  @Test
  void respectsLimitAndClampsIt() throws Exception {
    for (int i = 1; i <= 25; i++) {
      product("Peça %02d".formatted(i));
    }
    em.flush();

    mockMvc.perform(get("/api/products/suggestions").param("q", "vaso").param("limit", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", contains("Vaso azul", "Vasos")));
    mockMvc.perform(get("/api/products/suggestions").param("q", "peça"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(8))
            .andExpect(jsonPath("$[0]").value("Peça 01"));
    mockMvc.perform(get("/api/products/suggestions").param("q", "peça").param("limit", "500"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(20))
            .andExpect(jsonPath("$[19]").value("Peça 20"));
    mockMvc.perform(get("/api/products/suggestions").param("q", "peça").param("limit", "0"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1));
  }

  @Test
  void productListNameFilterIgnoresAccents() throws Exception {
    product("Vaso de Cerâmica");
    product("ceramica rústica");
    em.flush();

    mockMvc.perform(get("/api/products").param("name", "ceramica"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].name", containsInAnyOrder("Vaso de Cerâmica", "ceramica rústica")));
    mockMvc.perform(get("/api/products").param("name", "CERÂMICA"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].name", containsInAnyOrder("Vaso de Cerâmica", "ceramica rústica")));
    mockMvc.perform(get("/api/products").param("name", "rustica"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].name", contains("ceramica rústica")));
  }

  @Test
  void suggestionsIgnoreAccentsAndKeepOriginalSpelling() throws Exception {
    product("Cerâmica pintada");
    product("Vaso de cerâmica");
    em.flush();

    mockMvc.perform(get("/api/products/suggestions").param("q", "ceramica"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", contains("Cerâmica pintada", "Vaso de cerâmica")));
    mockMvc.perform(get("/api/products/suggestions").param("q", "decoracao"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", contains("Decoração")));
  }

  @Test
  void suggestionsDoNotDuplicateNamesThatDifferOnlyByAccents() throws Exception {
    product("Cerâmica");
    product("Ceramica");
    product("CERAMICA");
    em.flush();

    mockMvc.perform(get("/api/products/suggestions").param("q", "cerâm"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0]").value(org.hamcrest.Matchers.oneOf("Cerâmica", "Ceramica", "CERAMICA")));
  }

  @Test
  void detailedSuggestionsReturnTypeAndIdBySource() throws Exception {
    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "VASO"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(4))
            .andExpect(jsonPath("$[0].label").value("Vaso azul"))
            .andExpect(jsonPath("$[0].type").value("PRODUCT"))
            .andExpect(jsonPath("$[0].id").value(nullValue()))
            .andExpect(jsonPath("$[1].label").value("Vasos"))
            .andExpect(jsonPath("$[1].type").value("SUBCATEGORY"))
            .andExpect(jsonPath("$[1].id").value(vasos.getId().toString()))
            .andExpect(jsonPath("$[2].label").value("Kit vaso"))
            .andExpect(jsonPath("$[2].type").value("PRODUCT"))
            .andExpect(jsonPath("$[3].label").value("Mini vaso"));
    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "decoracao"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].label").value("Decoração"))
            .andExpect(jsonPath("$[0].type").value("CATEGORY"))
            .andExpect(jsonPath("$[0].id").value(decoracao.getId().toString()));
  }

  @Test
  void detailedSuggestionsPreferCategoryAndSubcategoryOverProductWithSameText() throws Exception {
    product("decoracao");
    CategoryModel papelaria = category("Papelaria", "papelaria");
    SubcategoryModel cadernos = subcategory(papelaria, "Cadernos", "cadernos");
    category("CADERNOS", "cadernos-categoria");
    product("cadernos");
    em.flush();

    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "decora"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].label").value("Decoração"))
            .andExpect(jsonPath("$[0].type").value("CATEGORY"))
            .andExpect(jsonPath("$[0].id").value(decoracao.getId().toString()));
    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "cadern"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].label").value("Cadernos"))
            .andExpect(jsonPath("$[0].type").value("SUBCATEGORY"))
            .andExpect(jsonPath("$[0].id").value(cadernos.getId().toString()));
    mockMvc.perform(get("/api/products/suggestions").param("q", "cadern"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", contains("Cadernos")));
  }

  @Test
  void detailedSuggestionsShortQueryReturnsEmptyList() throws Exception {
    mockMvc.perform(get("/api/products/suggestions/detailed"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", " v "))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
  }

  @Test
  void detailedSuggestionsRespectLimitAndClampIt() throws Exception {
    for (int i = 1; i <= 25; i++) {
      product("Peça %02d".formatted(i));
    }
    em.flush();

    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "vaso").param("limit", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].label", contains("Vaso azul", "Vasos")));
    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "peca"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(8));
    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "peca").param("limit", "500"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(20));
    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "peca").param("limit", "0"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1));
  }

  @Test
  void detailedSuggestionsArePublicAndDocumented() throws Exception {
    mockMvc.perform(get("/api/products/suggestions/detailed").param("q", "vaso"))
            .andExpect(status().isOk());
    mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/products/suggestions/detailed'].get.operationId")
                    .value("listDetailedSuggestions"))
            .andExpect(jsonPath("$.paths['/api/products/suggestions'].get.operationId").value("listSuggestions"))
            .andExpect(jsonPath("$.components.schemas.SearchSuggestionDTO.properties.id.nullable").value(true))
            .andExpect(jsonPath("$.components.schemas.SearchSuggestionDTO.properties.type.enum",
                    containsInAnyOrder("PRODUCT", "SUBCATEGORY", "CATEGORY")));
  }

  @Test
  void productDetailByIdStillWorks() throws Exception {
    mockMvc.perform(get("/api/products/{id}", vasoAzul.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(vasoAzul.getId().toString()))
            .andExpect(jsonPath("$.name").value("Vaso azul"))
            .andExpect(jsonPath("$.subcategory.name").value("Vasos"));
  }

  private CategoryModel category(String name, String slug) {
    CategoryModel category = new CategoryModel();
    category.setName(name);
    category.setSlug(slug);
    category.setSortOrder(0);
    em.persist(category);
    return category;
  }

  private SubcategoryModel subcategory(CategoryModel category, String name, String slug) {
    SubcategoryModel subcategory = new SubcategoryModel();
    subcategory.setCategory(category);
    subcategory.setName(name);
    subcategory.setSlug(slug);
    subcategory.setSortOrder(0);
    em.persist(subcategory);
    return subcategory;
  }

  private ProductModel product(String name) {
    ProductModel product = new ProductModel();
    product.setName(name);
    product.setPrice(BigDecimal.TEN);
    product.setMainImage("https://cdn.test/produto.webp");
    product.setIsFavorite(false);
    product.setInStock(true);
    product.setNumSells(0);
    product.setDiscount(BigDecimal.ZERO);
    product.setReviews(0);
    product.setStore(store);
    product.setSubcategory(vasos);
    em.persist(product);
    return product;
  }
}
