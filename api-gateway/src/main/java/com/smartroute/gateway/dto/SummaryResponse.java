package com.smartroute.gateway.dto;

import java.time.Instant;

/** Response of {@code GET /api/admin/monitoring/summary}. */
public record SummaryResponse(Instant generatedAt, int windowHours, long totalRequests, long errorRequests,
                              double errorRate, double avgResponseMs, long p95ResponseMs, long maxResponseMs,
                              ServiceCounts services, InstanceCounts instances) {

    public record ServiceCounts(int total, int up, int degraded, int down, int offline) {
    }

    public record InstanceCounts(int total, int up) {
    }
}
