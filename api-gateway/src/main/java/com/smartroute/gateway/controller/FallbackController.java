package com.smartroute.gateway.controller;

import com.smartroute.gateway.dto.ErrorBody;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

/**
 * Target of the circuit breaker {@code fallbackUri=forward:/fallback/<service-id>}.
 * When a downstream service is failing or too slow, the client gets this friendly 503 JSON
 * instead of a hanging request. {@code @RequestMapping} without a method accepts every HTTP verb.
 */
@RestController
@RequestMapping("/fallback/{serviceId}")
public class FallbackController {

    @RequestMapping
    public ResponseEntity<ErrorBody> fallback(@PathVariable("serviceId") String serviceId,
                                              ServerWebExchange exchange) {
        String message = serviceId + " is temporarily unavailable. Please try again later.";
        ErrorBody body = ErrorBody.of(HttpStatus.SERVICE_UNAVAILABLE, message,
                exchange.getRequest().getPath().value());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }
}
