package com.smartroute.gateway.service;

import java.time.Instant;

/** One instance as registered in Eureka (parsed from the {@code /eureka/apps} JSON). */
public record EurekaInstance(String serviceId, String instanceId, String host, int port, String status,
                             String homePageUrl, String healthCheckUrl, Instant registeredAt,
                             Instant lastRenewalAt, int renewalIntervalSeconds, int leaseDurationSeconds) {
}
