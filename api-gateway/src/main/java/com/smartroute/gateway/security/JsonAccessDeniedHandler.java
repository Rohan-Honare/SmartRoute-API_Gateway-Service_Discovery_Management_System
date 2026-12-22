package com.smartroute.gateway.security;

import com.smartroute.gateway.exception.JsonErrorWriter;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Called when the user is authenticated but lacks the required role (HTTP 403). */
@Component
public class JsonAccessDeniedHandler implements ServerAccessDeniedHandler {

    private final JsonErrorWriter errorWriter;

    public JsonAccessDeniedHandler(JsonErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, AccessDeniedException denied) {
        return errorWriter.write(exchange, HttpStatus.FORBIDDEN, "Access denied");
    }
}
