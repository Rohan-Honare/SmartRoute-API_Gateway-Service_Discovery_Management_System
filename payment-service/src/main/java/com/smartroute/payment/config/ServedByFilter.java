package com.smartroute.payment.config;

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
import java.util.regex.Pattern;

/**
 * Adds "X-Served-By: name:port" to every response so load balancing between instances can be
 * demonstrated, and logs one line per /api/ or /internal/ request. It runs before Spring
 * Security so that 401/403 responses are tagged and logged too. A well-formed X-Request-Id is
 * kept in the MDC so OrderClient can forward it to order-service.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ServedByFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_MDC_KEY = "requestId";

    private static final Logger log = LoggerFactory.getLogger(ServedByFilter.class);
    private static final Pattern SAFE_REQUEST_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private final String servedBy;
    private final String appName;
    private final String port;

    public ServedByFilter(@Value("${spring.application.name}") String appName,
                          @Value("${server.port:8084}") String port) {
        this.appName = appName;
        this.port = port;
        this.servedBy = appName + ":" + port;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long start = System.nanoTime();
        String headerValue = request.getHeader("X-Request-Id");
        String requestId = (headerValue != null && SAFE_REQUEST_ID.matcher(headerValue).matches())
                ? headerValue : null;

        response.setHeader("X-Served-By", servedBy);
        if (requestId != null) {
            MDC.put(REQUEST_ID_MDC_KEY, requestId);
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            String uri = request.getRequestURI();
            if (uri.startsWith("/api/") || uri.startsWith("/internal/")) {
                long ms = (System.nanoTime() - start) / 1_000_000;
                log.info("[{}:{}] {} {} -> {} ({} ms) requestId={}", appName, port, request.getMethod(),
                        uri, response.getStatus(), ms, requestId == null ? "-" : requestId);
            }
            MDC.remove(REQUEST_ID_MDC_KEY);
        }
    }
}
