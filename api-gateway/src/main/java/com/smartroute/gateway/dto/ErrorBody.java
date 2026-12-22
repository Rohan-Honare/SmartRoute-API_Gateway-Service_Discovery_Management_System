package com.smartroute.gateway.dto;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

import java.time.Instant;
import java.util.Map;

/** Common JSON error body used by every SmartRoute service (contract section 5). */
public record ErrorBody(Instant timestamp, int status, String error, String message, String path,
                        Map<String, String> details) {

    public static ErrorBody of(HttpStatusCode status, String message, String path) {
        HttpStatus resolved = HttpStatus.resolve(status.value());
        String reason = resolved != null ? resolved.getReasonPhrase() : "Error";
        return new ErrorBody(Instant.now(), status.value(), reason, message, path, null);
    }
}
