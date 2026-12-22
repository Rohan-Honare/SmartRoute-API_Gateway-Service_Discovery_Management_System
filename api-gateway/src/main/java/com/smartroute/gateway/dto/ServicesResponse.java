package com.smartroute.gateway.dto;

import java.time.Instant;
import java.util.List;

/** Response of {@code GET /api/admin/monitoring/services}. */
public record ServicesResponse(Instant generatedAt, boolean eurekaReachable, List<ServiceStatusDto> services) {
}
