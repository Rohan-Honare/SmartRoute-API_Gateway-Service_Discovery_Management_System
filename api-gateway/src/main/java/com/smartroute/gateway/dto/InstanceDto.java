package com.smartroute.gateway.dto;

import java.time.Instant;
import java.util.Map;

/** One registered service instance as shown on the monitoring pages. */
public record InstanceDto(String instanceId, String host, int port, String status, String healthStatus,
                          Long healthResponseMs, Map<String, String> healthComponents,
                          String homePageUrl, String healthCheckUrl, Instant registeredAt,
                          Instant lastRenewalAt, int renewalIntervalSeconds, int leaseDurationSeconds) {
}
