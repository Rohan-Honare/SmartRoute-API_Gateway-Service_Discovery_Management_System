package com.smartroute.user.exception;

import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.Map;

/**
 * The common JSON error body used by every SmartRoute service.
 * {@code details} is only filled for validation errors (field name to message).
 */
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
