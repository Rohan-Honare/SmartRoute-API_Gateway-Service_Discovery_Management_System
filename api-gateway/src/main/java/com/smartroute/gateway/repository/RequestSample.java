package com.smartroute.gateway.repository;

import java.time.Instant;

/**
 * Lightweight projection of an audit log row (only the columns the statistics need).
 * Loaded through a JPQL constructor expression so no full entities are materialised.
 */
public record RequestSample(Instant createdAt, Integer status, Long durationMs,
                            String serviceId, String method, String endpoint) {
}
