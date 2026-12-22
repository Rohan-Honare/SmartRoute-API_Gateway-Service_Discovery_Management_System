package com.smartroute.gateway.util;

import org.springframework.http.server.reactive.ServerHttpRequest;

import java.net.InetSocketAddress;

/**
 * Works out the IP address of the caller. The first value of {@code X-Forwarded-For} wins
 * (the gateway may sit behind a proxy), otherwise the TCP remote address is used.
 * Shared by the rate limiter key resolver and the request logging filter.
 */
public final class ClientIpResolver {

    private static final int MAX_LENGTH = 64;

    private ClientIpResolver() {
    }

    public static String resolve(ServerHttpRequest request) {
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (!first.isEmpty()) {
                return truncate(first);
            }
        }
        InetSocketAddress remote = request.getRemoteAddress();
        if (remote != null && remote.getAddress() != null) {
            return truncate(remote.getAddress().getHostAddress());
        }
        return "unknown";
    }

    private static String truncate(String value) {
        return value.length() > MAX_LENGTH ? value.substring(0, MAX_LENGTH) : value;
    }
}
