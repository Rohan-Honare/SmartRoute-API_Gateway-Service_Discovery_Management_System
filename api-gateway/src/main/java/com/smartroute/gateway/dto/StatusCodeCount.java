package com.smartroute.gateway.dto;

/** Number of requests per HTTP status group (2xx, 3xx, 4xx, 5xx). */
public record StatusCodeCount(String group, long count) {
}
