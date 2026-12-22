package com.smartroute.order.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Adds the X-Served-By response header (service name and port) so you can see which instance
 * answered, and logs one line per /api or /internal request. It runs first (highest precedence) so
 * even 401/403 answers from Spring Security carry the header. The incoming X-Request-Id is put in
 * the MDC so ProductClient can forward it to product-service.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ServedByFilter extends OncePerRequestFilter {

    public static final String MDC_REQUEST_ID = "requestId";

    private static final Logger log = LoggerFactory.getLogger(ServedByFilter.class);

    private final String servedBy;

    public ServedByFilter(@Value("${spring.application.name}") String applicationName,
                          @Value("${server.port}") String port) {
        this.servedBy = applicationName + ":" + port;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("X-Served-By", servedBy);
        String requestId = sanitize(request.getHeader("X-Request-Id"));
        if (requestId != null) {
            MDC.put(MDC_REQUEST_ID, requestId);
        }
        long start = System.nanoTime();
        try {
            chain.doFilter(request, response);
        } finally {
            String uri = request.getRequestURI();
            if (uri.startsWith("/api/") || uri.startsWith("/internal/")) {
                long millis = (System.nanoTime() - start) / 1_000_000;
                log.info("[{}] {} {} -> {} ({} ms) requestId={}", servedBy, request.getMethod(), uri,
                        response.getStatus(), millis, requestId == null ? "-" : requestId);
            }
            MDC.remove(MDC_REQUEST_ID);
        }
    }

    /** Keeps only safe characters so a client cannot inject line breaks into logs or headers. */
    private static String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String cleaned = value.replaceAll("[^A-Za-z0-9._\\-]", "");
        if (cleaned.length() > 64) {
            cleaned = cleaned.substring(0, 64);
        }
        return cleaned.isEmpty() ? null : cleaned;
    }
}
