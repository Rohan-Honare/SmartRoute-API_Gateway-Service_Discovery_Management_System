package com.smartroute.product.controller;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.smartroute.product.entity.Category;
import com.smartroute.product.entity.Product;
import com.smartroute.product.repository.CategoryRepository;
import com.smartroute.product.repository.ProductRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** End-to-end tests of /api/products and /internal/products through the real security chain, with H2. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductControllerIntegrationTest {

    private static final String INTERNAL_KEY = "test-internal-key";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private Category books;
    private Category audio;
    private Product javaBook;
    private Product spring;
    private Product earbuds;
    private Product hidden;

    @BeforeEach
    void setUp() {
        productRepository.deleteAll();
        categoryRepository.deleteAll();
        books = categoryRepository.save(new Category("Books", null));
        audio = categoryRepository.save(new Category("Audio", null));
        javaBook = save("Effective Java", "BOOK-1", "749.00", 10, true, books, "Java best practices");
        spring = save("Spring in Action", "BOOK-2", "899.00", 5, true, books, "Spring Boot guide");
        earbuds = save("Wireless Earbuds", "AUDIO-1", "1999.00", 20, true, audio, "Bluetooth audio");
        hidden = save("Retired Gadget", "OLD-1", "10.00", 1, false, audio, "Not for sale");
    }

    private Product save(String name, String sku, String price, int stock, boolean active, Category c, String desc) {
        Product p = new Product();
        p.setName(name);
        p.setSku(sku);
        p.setPrice(new BigDecimal(price));
        p.setStockQuantity(stock);
        p.setActive(active);
        p.setCategory(c);
        p.setDescription(desc);
        return productRepository.save(p);
    }

    private JwtRequestPostProcessor admin() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private JwtRequestPostProcessor user() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private String productJson(String sku, String price) {
        return "{\"name\":\"New Product\",\"description\":\"desc\",\"sku\":\"" + sku + "\",\"price\":" + price
                + ",\"stockQuantity\":4,\"categoryId\":" + books.getId() + "}";
    }

    private String token(String issuer, Instant issuedAt, Instant expiresAt) {
        SecretKeySpec key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("1")
                .claim("roles", List.of("ADMIN", "USER"))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    // ---------- public reads ----------

    @Test
    void anonymousListShowsOnlyActiveProductsAndServedByHeader() throws Exception {
        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Served-By", "product-service:8082"))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void adminSeesInactiveProductsAndCanFilterOnActive() throws Exception {
        mockMvc.perform(get("/api/products").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));
        mockMvc.perform(get("/api/products").param("active", "false").with(admin()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("OLD-1"));
    }

    @Test
    void nonAdminCannotUseActiveFalseToSeeHiddenProducts() throws Exception {
        mockMvc.perform(get("/api/products").param("active", "false").with(user()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void searchMatchesNameSkuAndDescriptionCaseInsensitively() throws Exception {
        mockMvc.perform(get("/api/products").param("search", "JAVA"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("BOOK-1"));
        mockMvc.perform(get("/api/products").param("search", "audio-1"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Wireless Earbuds"));
        mockMvc.perform(get("/api/products").param("search", "no such text"))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/products").param("search", "spring boot"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void filtersByCategoryAndPriceRange() throws Exception {
        mockMvc.perform(get("/api/products").param("categoryId", String.valueOf(books.getId())))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/products").param("minPrice", "800").param("maxPrice", "1000"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("BOOK-2"));
    }

    @Test
    void paginationSplitsResults() throws Exception {
        mockMvc.perform(get("/api/products").param("size", "2").param("page", "1").param("sort", "id,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void sizeIsCappedAtOneHundred() throws Exception {
        mockMvc.perform(get("/api/products").param("size", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void sortsByPriceAscendingAndDescending() throws Exception {
        mockMvc.perform(get("/api/products").param("sort", "price,asc"))
                .andExpect(jsonPath("$.content[0].sku").value("BOOK-1"))
                .andExpect(jsonPath("$.content[2].sku").value("AUDIO-1"));
        mockMvc.perform(get("/api/products").param("sort", "price,desc"))
                .andExpect(jsonPath("$.content[0].sku").value("AUDIO-1"));
    }

    @Test
    void unknownSortFieldReturns400() throws Exception {
        mockMvc.perform(get("/api/products").param("sort", "passwordHash,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/products"));
    }

    @Test
    void invalidNumberParameterReturns400() throws Exception {
        mockMvc.perform(get("/api/products").param("page", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getByIdHidesInactiveProductFromNonAdmins() throws Exception {
        mockMvc.perform(get("/api/products/" + javaBook.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryName").value("Books"))
                .andExpect(jsonPath("$.price").value(749.00));
        mockMvc.perform(get("/api/products/" + hidden.getId()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/products/" + hidden.getId()).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    // ---------- writes and security ----------

    @Test
    void adminCreatesProduct() throws Exception {
        mockMvc.perform(post("/api/products").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("NEW-1", "99.50")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.sku").value("NEW-1"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.categoryName").value("Books"));
    }

    @Test
    void userCannotCreateProduct() throws Exception {
        mockMvc.perform(post("/api/products").with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("NEW-1", "99.50")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void anonymousCannotCreateProduct() throws Exception {
        mockMvc.perform(post("/api/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("NEW-1", "99.50")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"))
                .andExpect(jsonPath("$.path").value("/api/products"));
    }

    @Test
    void invalidBodyReturns400WithFieldDetails() throws Exception {
        mockMvc.perform(post("/api/products").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"sku\":\"AB\",\"price\":0,\"stockQuantity\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.details.price").value("must be greater than 0"))
                .andExpect(jsonPath("$.details.name").exists())
                .andExpect(jsonPath("$.details.sku").exists())
                .andExpect(jsonPath("$.details.stockQuantity").exists())
                .andExpect(jsonPath("$.details.categoryId").exists());
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mockMvc.perform(post("/api/products").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateSkuReturns409() throws Exception {
        mockMvc.perform(post("/api/products").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("BOOK-1", "10.00")))
                .andExpect(status().isConflict());
    }

    @Test
    void unknownCategoryReturns404() throws Exception {
        mockMvc.perform(post("/api/products").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Thing\",\"sku\":\"THING-1\",\"price\":5,\"stockQuantity\":1,"
                                + "\"categoryId\":999999}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminUpdatesAndDeletesProduct() throws Exception {
        mockMvc.perform(put("/api/products/" + javaBook.getId()).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("BOOK-1", "700.00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(700.00))
                .andExpect(jsonPath("$.name").value("New Product"));
        mockMvc.perform(put("/api/products/" + javaBook.getId()).with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("BOOK-2", "700.00")))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/api/products/" + javaBook.getId()).with(admin()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/products/" + javaBook.getId()).with(admin()))
                .andExpect(status().isNotFound());
    }

    @Test
    void userCannotDeleteProduct() throws Exception {
        mockMvc.perform(delete("/api/products/" + javaBook.getId()).with(user()))
                .andExpect(status().isForbidden());
    }

    // ---------- real JWTs (decoder, issuer and expiry) ----------

    @Test
    void validAdminTokenIsAccepted() throws Exception {
        Instant now = Instant.now();
        String token = token("smartroute", now, now.plus(1, ChronoUnit.HOURS));
        mockMvc.perform(post("/api/products").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productJson("JWT-1", "20.00")))
                .andExpect(status().isCreated());
    }

    @Test
    void expiredTokenGetsTokenExpiredMessage() throws Exception {
        Instant now = Instant.now();
        String token = token("smartroute", now.minus(3, ChronoUnit.HOURS), now.minus(2, ChronoUnit.HOURS));
        mockMvc.perform(get("/api/products").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Token expired"));
    }

    @Test
    void tokenWithWrongIssuerIsInvalid() throws Exception {
        Instant now = Instant.now();
        String token = token("someone-else", now, now.plus(1, ChronoUnit.HOURS));
        mockMvc.perform(get("/api/products").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid token"));
    }

    // ---------- internal endpoints ----------

    private String stockJson(Product product, int quantity) {
        return "{\"items\":[{\"productId\":" + product.getId() + ",\"quantity\":" + quantity + "}]}";
    }

    @Test
    void reserveWithoutKeyIsUnauthorized() throws Exception {
        mockMvc.perform(post("/internal/products/reserve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stockJson(javaBook, 1)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void reserveWithWrongKeyIsUnauthorized() throws Exception {
        mockMvc.perform(post("/internal/products/reserve").header("X-Internal-Key", "wrong")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stockJson(javaBook, 1)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void userJwtDoesNotReplaceInternalKey() throws Exception {
        mockMvc.perform(post("/internal/products/reserve").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stockJson(javaBook, 1)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void reserveWithKeyReturnsSnapshotAndReleaseRestores() throws Exception {
        mockMvc.perform(post("/internal/products/reserve").header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stockJson(javaBook, 3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].productId").value(javaBook.getId()))
                .andExpect(jsonPath("$.items[0].productName").value("Effective Java"))
                .andExpect(jsonPath("$.items[0].unitPrice").value(749.00))
                .andExpect(jsonPath("$.items[0].quantity").value(3));
        mockMvc.perform(get("/api/products/" + javaBook.getId()))
                .andExpect(jsonPath("$.stockQuantity").value(7));

        mockMvc.perform(post("/internal/products/release").header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stockJson(javaBook, 3)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/products/" + javaBook.getId()))
                .andExpect(jsonPath("$.stockQuantity").value(10));
    }

    @Test
    void reserveMoreThanAvailableIsConflict() throws Exception {
        mockMvc.perform(post("/internal/products/reserve").header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stockJson(spring, 50)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Insufficient stock for product " + spring.getId()));
    }

    @Test
    void reserveInactiveProductIsNotFound() throws Exception {
        mockMvc.perform(post("/internal/products/reserve").header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(stockJson(hidden, 1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void reserveWithEmptyItemsIsBadRequest() throws Exception {
        mockMvc.perform(post("/internal/products/reserve").header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)));
    }

    @Test
    void healthEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }
}
