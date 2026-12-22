package com.smartroute.product.exception;

import java.time.Instant;
import java.util.Map;

/**
 * The common JSON error body shared by every SmartRoute service (see service-contract.md section 5).
 * "details" is only filled for validation errors (field name to message), otherwise it is null.
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> details) {
}
