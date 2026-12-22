package com.smartroute.gateway.dto;

import java.time.Instant;

/** Already validated filter values of {@code GET /api/admin/monitoring/logs}; null means "no filter". */
public record LogQuery(int page, int size, String method, Integer status, String statusGroup,
                       String service, String search, Instant from, Instant to) {
}
