package com.smartroute.gateway.security;

import com.smartroute.gateway.exception.JsonErrorWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Locale;

/**
 * Called when a request needs authentication but has none or a bad one (HTTP 401).
 * It tells the client why: missing token, expired token or invalid token.
 * The token itself is never logged.
 */
@Component
public class JsonAuthenticationEntryPoint implements ServerAuthenticationEntryPoint {

    private static final Logger log = LoggerFactory.getLogger(JsonAuthenticationEntryPoint.class);

    private final JsonErrorWriter errorWriter;

    public JsonAuthenticationEntryPoint(JsonErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException ex) {
        String message;
        if (ex instanceof OAuth2AuthenticationException) {
            message = isExpired(ex) ? "Token expired" : "Invalid token";
        } else {
            message = "Authentication required";
        }
        log.debug("401 for {} {}: {}", exchange.getRequest().getMethod(),
                exchange.getRequest().getPath().value(), message);
        exchange.getResponse().getHeaders().set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, message);
    }

    /** The JWT validator reports an expired token as "Jwt expired at ..." somewhere in the cause chain. */
    static boolean isExpired(Throwable ex) {
        Throwable current = ex;
        int depth = 0;
        while (current != null && depth < 10) {
            String text = current.getMessage();
            if (text != null && text.toLowerCase(Locale.ROOT).contains("expired")) {
                return true;
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }
}
