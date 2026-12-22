package com.smartroute.gateway.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.smartroute.gateway.dto.SummaryResponse;
import com.smartroute.gateway.service.MonitoringService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

/**
 * Starts the whole gateway (H2 instead of MySQL, no Eureka) and checks the security rules.
 * No test here needs Redis or a registered service.
 */
@SpringBootTest
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class JwtSecurityIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    @Value("${app.jwt.secret}")
    private String secret;

    @MockitoBean
    private MonitoringService monitoringService;

    private String token(List<String> roles, Instant issuedAt, Instant expiresAt, String signingSecret) {
        SecretKey key = new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("smartroute")
                .subject("3")
                .claim("email", "user@example.com")
                .claim("name", "Test User")
                .claim("roles", roles)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private String validToken(List<String> roles) {
        Instant now = Instant.now();
        return token(roles, now, now.plus(Duration.ofHours(1)), secret);
    }

    @Test
    void missingTokenOnProtectedPathIs401Json() {
        webTestClient.get().uri("/api/orders")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.error").isEqualTo("Unauthorized")
                .jsonPath("$.message").isEqualTo("Authentication required");
    }

    @Test
    void garbageTokenIs401() {
        webTestClient.get().uri("/api/orders")
                .header("Authorization", "Bearer not-a-real-token")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.message").isEqualTo("Invalid token");
    }

    @Test
    void tokenSignedWithOtherSecretIs401() {
        Instant now = Instant.now();
        String forged = token(List.of("ADMIN"), now, now.plus(Duration.ofHours(1)),
                "another-secret-that-is-also-long-enough-0123456789");
        webTestClient.get().uri("/api/admin/monitoring/summary")
                .header("Authorization", "Bearer " + forged)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.message").isEqualTo("Invalid token");
    }

    @Test
    void expiredTokenIs401WithExpiredMessage() {
        Instant now = Instant.now();
        String expired = token(List.of("USER"), now.minus(Duration.ofHours(2)), now.minus(Duration.ofHours(1)),
                secret);
        webTestClient.get().uri("/api/orders")
                .header("Authorization", "Bearer " + expired)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.message").value(message -> assertThat(String.valueOf(message)).contains("expired"));
    }

    @Test
    void userTokenOnAdminEndpointIs403() {
        webTestClient.get().uri("/api/admin/monitoring/summary")
                .header("Authorization", "Bearer " + validToken(List.of("USER")))
                .exchange()
                .expectStatus().isForbidden()
                .expectBody()
                .jsonPath("$.status").isEqualTo(403)
                .jsonPath("$.message").isEqualTo("Access denied");
    }

    @Test
    void adminTokenOnAdminEndpointIs200() {
        Instant now = Instant.now();
        SummaryResponse summary = new SummaryResponse(now, 24, 10, 1, 10.0, 20.5, 40L, 80L,
                new SummaryResponse.ServiceCounts(5, 5, 0, 0, 0), new SummaryResponse.InstanceCounts(5, 5));
        when(monitoringService.summary(anyInt())).thenReturn(Mono.just(summary));

        webTestClient.get().uri("/api/admin/monitoring/summary?hours=24")
                .header("Authorization", "Bearer " + validToken(List.of("ADMIN", "USER")))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.totalRequests").isEqualTo(10)
                .jsonPath("$.windowHours").isEqualTo(24);
    }

    @Test
    void publicProductsGetIsNotRejectedBySecurity() {
        WebTestClient patient = webTestClient.mutate().responseTimeout(Duration.ofSeconds(30)).build();
        EntityExchangeResult<byte[]> result = patient.get().uri("/api/products")
                .exchange()
                .expectBody()
                .returnResult();
        int status = result.getStatus().value();
        assertThat(status).isNotEqualTo(401);
        assertThat(status).isNotEqualTo(403);
    }
}
