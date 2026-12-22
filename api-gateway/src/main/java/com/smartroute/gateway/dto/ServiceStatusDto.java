package com.smartroute.gateway.dto;

import java.time.Instant;
import java.util.List;

/** One logical service (all its instances) with an aggregated status. */
public record ServiceStatusDto(String serviceId, String status, int instanceCount, int upCount,
                               Instant lastSeen, List<InstanceDto> instances) {
}
