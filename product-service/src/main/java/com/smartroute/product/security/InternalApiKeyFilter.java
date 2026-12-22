package com.smartroute.product.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Guards /internal/** with a shared secret sent in the X-Internal-Key header. It is deliberately
 * NOT a @Component: it is created inside SecurityConfig and added to the security chain only,
 * so Spring Boot does not also register it as a plain servlet filter. The comparison uses
 * MessageDigest.isEqual, which takes the same time whatever the input (no timing attack).
 * The key itself is never logged.
 */
public class InternalApiKeyFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Internal-Key";

    private static final Logger log = LoggerFactory.getLogger(InternalApiKeyFilter.class);

    private final byte[] expectedKey;
    private final ErrorResponseWriter errorWriter;

    public InternalApiKeyFilter(String apiKey, ErrorResponseWriter errorWriter) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("app.internal.api-key (INTERNAL_API_KEY) must be configured");
        }
        this.expectedKey = apiKey.getBytes(StandardCharsets.UTF_8);
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !(uri.equals("/internal") || uri.startsWith("/internal/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        if (provided == null || provided.isEmpty()) {
            log.warn("Internal call without {} header: {} {}", HEADER, request.getMethod(), request.getRequestURI());
            errorWriter.write(request, response, HttpStatus.UNAUTHORIZED, "Internal API key required");
            return;
        }
        if (!MessageDigest.isEqual(provided.getBytes(StandardCharsets.UTF_8), expectedKey)) {
            log.warn("Internal call with wrong {}: {} {}", HEADER, request.getMethod(), request.getRequestURI());
            errorWriter.write(request, response, HttpStatus.UNAUTHORIZED, "Invalid internal API key");
            return;
        }
        chain.doFilter(request, response);
    }
}
