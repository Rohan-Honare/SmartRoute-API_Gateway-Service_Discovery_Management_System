package com.smartroute.product.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartroute.product.entity.Category;
import com.smartroute.product.entity.Product;
import com.smartroute.product.repository.CategoryRepository;
import com.smartroute.product.repository.ProductRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** End-to-end tests of /api/categories through the real security chain, with H2. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CategoryControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    private Category books;

    @BeforeEach
    void setUp() {
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        books = categoryRepository.save(new Category("Books", "All books"));
        categoryRepository.save(new Category("Audio", null));
    }

    private JwtRequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private JwtRequestPostProcessor user() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @Test
    void listIsPublicAndSortedByName() throws Exception {
        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Audio"))
                .andExpect(jsonPath("$[1].name").value("Books"))
                .andExpect(jsonPath("$[1].productCount").value(0));
    }

    @Test
    void getByIdIsPublicAndUnknownIs404() throws Exception {
        mockMvc.perform(get("/api/categories/" + books.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Books"));
        mockMvc.perform(get("/api/categories/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.path").value("/api/categories/999999"));
    }

    @Test
    void adminCanCreate() throws Exception {
        mockMvc.perform(post("/api/categories").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Toys\",\"description\":\"Toys and games\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Toys"))
                .andExpect(jsonPath("$.productCount").value(0));
    }

    @Test
    void userCannotCreate() throws Exception {
        mockMvc.perform(post("/api/categories").with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Toys\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void anonymousCannotCreate() throws Exception {
        mockMvc.perform(post("/api/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Toys\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void invalidTokenGetsInvalidTokenMessage() throws Exception {
        mockMvc.perform(get("/api/categories").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid token"));
    }

    @Test
    void shortNameFailsValidation() throws Exception {
        mockMvc.perform(post("/api/categories").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.details.name").exists());
    }

    @Test
    void duplicateNameIsConflict() throws Exception {
        mockMvc.perform(post("/api/categories").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"books\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void adminCanUpdate() throws Exception {
        mockMvc.perform(put("/api/categories/" + books.getId()).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Novels\",\"description\":\"Fiction\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Novels"));
    }

    @Test
    void deleteEmptyCategoryReturns204() throws Exception {
        mockMvc.perform(delete("/api/categories/" + books.getId()).with(admin()))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteCategoryWithProductsIsConflict() throws Exception {
        Product p = new Product();
        p.setName("Effective Java");
        p.setSku("BOOK-9");
        p.setPrice(new BigDecimal("749.00"));
        p.setStockQuantity(3);
        p.setCategory(books);
        productRepository.save(p);

        mockMvc.perform(delete("/api/categories/" + books.getId()).with(admin()))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/categories/" + books.getId()))
                .andExpect(jsonPath("$.productCount").value(1));
    }
}
