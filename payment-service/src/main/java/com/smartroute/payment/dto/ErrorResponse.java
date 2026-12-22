package com.smartroute.payment.dto;

import java.time.Instant;
import java.util.Map;

/** Error body used by every SmartRoute service (contract section 5). details is null unless validation failed. */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> details) {
}
