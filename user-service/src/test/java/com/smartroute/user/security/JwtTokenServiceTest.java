package com.smartroute.user.security;

import com.smartroute.user.config.JwtConfig;
import com.smartroute.user.entity.Role;
import com.smartroute.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class JwtTokenServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-1234567890";

    private JwtTokenService tokenService;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() {
        JwtConfig config = new JwtConfig();
        SecretKey key = config.jwtSecretKey(SECRET);
        JwtEncoder encoder = config.jwtEncoder(key);
        decoder = config.jwtDecoder(key, "smartroute");
        tokenService = new JwtTokenService(encoder, "smartroute", 60);
    }

    @Test
    void tokenContainsContractClaims() {
        User user = new User();
        user.setId(3L);
        user.setEmail("rohan@example.com");
        user.setFullName("Rohan Honare");
        user.getRoles().add(new Role("USER"));
        user.getRoles().add(new Role("ADMIN"));

        String token = tokenService.issueToken(user);
        Jwt jwt = decoder.decode(token);

        assertEquals("smartroute", jwt.getClaimAsString("iss"));
        assertEquals("3", jwt.getSubject());
        assertEquals("rohan@example.com", jwt.getClaimAsString("email"));
        assertEquals("Rohan Honare", jwt.getClaimAsString("name"));
        assertEquals(List.of("ADMIN", "USER"), jwt.getClaimAsStringList("roles"));
        assertNotNull(jwt.getIssuedAt());
        assertNotNull(jwt.getExpiresAt());
        assertEquals(Duration.ofMinutes(60), Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()));
        assertEquals("HS256", jwt.getHeaders().get("alg"));
        assertEquals(3600L, tokenService.getExpiresInSeconds());
    }

    @Test
    void tokenSignedWithOtherSecretIsRejected() {
        User user = new User();
        user.setId(1L);
        user.setEmail("a@example.com");
        user.setFullName("Some One");
        user.getRoles().add(new Role("USER"));
        String token = tokenService.issueToken(user);

        JwtConfig config = new JwtConfig();
        JwtDecoder otherDecoder = config.jwtDecoder(
                config.jwtSecretKey("another-secret-another-secret-0987654321"), "smartroute");

        assertThrows(JwtException.class, () -> otherDecoder.decode(token));
    }

    @Test
    void shortSecretFailsFast() {
        JwtConfig config = new JwtConfig();
        assertThrows(IllegalStateException.class, () -> config.jwtSecretKey("too-short"));
    }
}
