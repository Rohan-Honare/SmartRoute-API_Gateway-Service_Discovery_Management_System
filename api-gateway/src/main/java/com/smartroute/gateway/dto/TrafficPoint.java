package com.smartroute.gateway.dto;

import java.time.Instant;

/** One time bucket of the traffic chart. */
public record TrafficPoint(Instant bucket, long requests, long errors, double avgResponseMs) {
}
