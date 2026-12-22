package com.smartroute.payment.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Answers 401 with the JSON error body. Three cases: no token ("Authentication required"),
 * expired token ("Token expired") and any other bad token ("Invalid token").
 * The token itself is never logged.
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final Logger log = LoggerFactory.getLogger(RestAuthenticationEntryPoint.class);

    private final JsonErrorWriter errorWriter;

    public RestAuthenticationEntryPoint(JsonErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        String message = "Authentication required";
        if (authException instanceof OAuth2AuthenticationException) {
            // Bearer token was present but rejected (InvalidBearerTokenException is a subclass).
            message = isExpired(authException) ? "Token expired" : "Invalid token";
        }
        log.debug("Rejected unauthenticated request to {}: {}", request.getRequestURI(), message);
        errorWriter.write(request, response, HttpStatus.UNAUTHORIZED, message);
    }

    /** The JWT decoder reports expiry as "Jwt expired at ..." somewhere in the cause chain. */
    private static boolean isExpired(Throwable error) {
        Throwable current = error;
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
