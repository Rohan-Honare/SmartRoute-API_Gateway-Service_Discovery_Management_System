package com.smartroute.gateway.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Turns every unhandled exception of the gateway (no route, no instance available, timeout,
 * unexpected error) into the standard JSON error body.
 *
 * <p>{@code @Order(-2)} makes it run before Spring Boot's default error handler (order -1),
 * which would otherwise produce its own response format. The status of a
 * {@code ResponseStatusException} is preserved (404 no route, 503 no instance, 504 timeout).</p>
 */
@Component
@Order(-2)
public class GlobalErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalErrorWebExceptionHandler.class);

    private final JsonErrorWriter errorWriter;

    public GlobalErrorWebExceptionHandler(JsonErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }
        HttpStatusCode status = ErrorStatusMapper.statusFor(ex);
        String message = ErrorStatusMapper.messageFor(ex, status);
        String path = exchange.getRequest().getPath().value();

        if (status.value() == 500) {
            log.error("Unexpected error on {} {}", exchange.getRequest().getMethod(), path, ex);
        } else if (status.is5xxServerError()) {
            log.warn("Gateway error {} on {} {}: {}", status.value(), exchange.getRequest().getMethod(),
                    path, ex.getMessage());
        } else {
            log.debug("Request failed with {} on {}: {}", status.value(), path, ex.getMessage());
        }
        return errorWriter.write(exchange, status, message);
    }
}
