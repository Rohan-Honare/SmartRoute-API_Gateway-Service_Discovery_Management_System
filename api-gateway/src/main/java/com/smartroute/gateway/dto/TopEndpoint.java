package com.smartroute.gateway.dto;

/** Busiest or slowest endpoint (path with ids normalised to {id}). */
public record TopEndpoint(String method, String endpoint, long requests, long errors, double avgResponseMs) {
}
