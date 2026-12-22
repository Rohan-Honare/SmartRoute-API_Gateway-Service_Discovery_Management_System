package com.smartroute.user.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Adds the response header {@code X-Served-By: <service>:<port>} and logs one line per API request.
 * It is used to demonstrate load balancing: the header shows which instance answered.
 * It runs first (highest precedence) so even 401/403 responses from Spring Security carry the header.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ServedByFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ServedByFilter.class);

    private final String serviceName;
    private final String port;

    public ServedByFilter(@Value("${spring.application.name}") String serviceName,
                          @Value("${server.port:8081}") String port) {
        this.serviceName = serviceName;
        this.port = port;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String servedBy = serviceName + ":" + port;
        response.setHeader("X-Served-By", servedBy);

        String uri = request.getRequestURI();
        boolean loggable = uri.startsWith("/api/") || uri.startsWith("/internal/");
        long start = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            if (loggable) {
                long millis = (System.nanoTime() - start) / 1_000_000;
                String requestId = request.getHeader("X-Request-Id");
                log.info("[{}] {} {} -> {} ({} ms) requestId={}", servedBy, request.getMethod(), uri,
                        response.getStatus(), millis, requestId == null || requestId.isBlank() ? "-" : requestId);
            }
        }
    }
}
