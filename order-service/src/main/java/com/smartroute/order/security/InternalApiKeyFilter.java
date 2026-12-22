package com.smartroute.order.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Protects /internal/** (service to service calls). The caller must send header X-Internal-Key
 * equal to app.internal.api-key. The comparison is constant-time (MessageDigest.isEqual) so the
 * key cannot be guessed by measuring response times. This class is deliberately NOT a @Component:
 * it is created inside SecurityConfig and added to the security chain only, so Spring Boot does
 * not also register it as a plain servlet filter.
 */
public class InternalApiKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Internal-Key";

    private static final Logger log = LoggerFactory.getLogger(InternalApiKeyFilter.class);

    private final byte[] expectedKey;
    private final JsonErrorWriter writer;

    public InternalApiKeyFilter(String expectedKey, JsonErrorWriter writer) {
        if (expectedKey == null || expectedKey.isBlank()) {
            throw new IllegalStateException("app.internal.api-key (INTERNAL_API_KEY) must not be empty");
        }
        this.expectedKey = expectedKey.getBytes(StandardCharsets.UTF_8);
        this.writer = writer;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        boolean valid = provided != null
                && MessageDigest.isEqual(provided.getBytes(StandardCharsets.UTF_8), expectedKey);
        if (!valid) {
            log.warn("Rejected internal call {} {}: missing or wrong {} header", request.getMethod(),
                    request.getRequestURI(), HEADER);
            writer.write(request, response, HttpStatus.UNAUTHORIZED, "Invalid or missing internal API key");
            return;
        }
        chain.doFilter(request, response);
    }
}
