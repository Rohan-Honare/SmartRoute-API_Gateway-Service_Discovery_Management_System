package com.smartroute.user.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartroute.user.exception.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

/**
 * Called by Spring Security when a request needs authentication but has none (or a bad token).
 * Writes the common JSON error body with HTTP 401 and a message that tells the three cases apart:
 * missing token, expired token, invalid token.
 */
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final Logger log = LoggerFactory.getLogger(RestAuthenticationEntryPoint.class);

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        String message = "Authentication required";
        if (authException instanceof OAuth2AuthenticationException) {
            message = isExpired(authException) ? "Token expired" : "Invalid token";
        }
        log.debug("401 for {} {}: {}", request.getMethod(), request.getRequestURI(), message);

        ErrorResponse body = ErrorResponse.of(HttpStatus.UNAUTHORIZED, message, request.getRequestURI(), null);
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setHeader("WWW-Authenticate", "Bearer");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), body);
    }

    /** The decoder reports expiry as "Jwt expired at ..." somewhere in the cause chain. */
    private static boolean isExpired(Throwable throwable) {
        Throwable current = throwable;
        int depth = 0;
        while (current != null && depth < 10) {
            String text = current.getMessage();
            if (text != null && text.toLowerCase().contains("expired")) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }
}
