package com.smartroute.order.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

/**
 * Called when a request is not authenticated (401). It tells the three cases apart:
 * no token ("Authentication required"), expired token ("Token expired") and any other bad token
 * ("Invalid token"). The token itself is never logged or echoed.
 */
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final JsonErrorWriter writer;

    public RestAuthenticationEntryPoint(JsonErrorWriter writer) {
        this.writer = writer;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        writer.write(request, response, HttpStatus.UNAUTHORIZED, resolveMessage(authException));
    }

    static String resolveMessage(AuthenticationException ex) {
        if (ex instanceof OAuth2AuthenticationException) {
            Throwable current = ex;
            for (int depth = 0; current != null && depth < 10; depth++) {
                String text = current.getMessage();
                if (text != null && text.toLowerCase().contains("expired")) {
                    return "Token expired";
                }
                current = current.getCause();
            }
            return "Invalid token";
        }
        return "Authentication required";
    }
}
