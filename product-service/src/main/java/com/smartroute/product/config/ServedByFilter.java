package com.smartroute.product.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Adds "X-Served-By: product-service:<port>" to every response and logs API calls. With two
 * instances running (ports 8082 and 8092) this header shows which one answered, which is how
 * gateway load balancing is demonstrated. It runs first so even 401/403 responses carry the header.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ServedByFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ServedByFilter.class);

    private final String servedBy;

    public ServedByFilter(@Value("${spring.application.name}") String applicationName,
                          @Value("${server.port:8082}") String port) {
        this.servedBy = applicationName + ":" + port;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        response.setHeader("X-Served-By", servedBy);
        long start = System.currentTimeMillis();
        try {
            chain.doFilter(request, response);
        } finally {
            String uri = request.getRequestURI();
            if (uri.startsWith("/api/") || uri.startsWith("/internal/")) {
                String requestId = request.getHeader("X-Request-Id");
                log.info("[{}] {} {} -> {} ({} ms) requestId={}", servedBy, request.getMethod(), uri,
                        response.getStatus(), System.currentTimeMillis() - start,
                        requestId == null || requestId.isBlank() ? "-" : requestId);
            }
        }
    }
}
