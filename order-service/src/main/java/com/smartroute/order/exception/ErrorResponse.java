package com.smartroute.order.exception;

import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Map;

/** The common error body used by every SmartRoute service (contract section 5). */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> details) {

    public static ErrorResponse of(HttpStatus status, String message, String path, Map<String, String> details) {
        return new ErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(), message, path, details);
    }
}
