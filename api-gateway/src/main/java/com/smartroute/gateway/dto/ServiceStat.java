package com.smartroute.gateway.dto;

/** Per target service statistics. */
public record ServiceStat(String service, long requests, long errors, double errorRate,
                          double avgResponseMs, long maxResponseMs) {
}
