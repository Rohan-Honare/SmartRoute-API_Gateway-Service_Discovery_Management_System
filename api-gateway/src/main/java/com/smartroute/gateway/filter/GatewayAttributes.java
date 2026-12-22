package com.smartroute.gateway.filter;

import org.springframework.web.server.ServerWebExchange;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Names of the exchange attributes and headers shared between the gateway filters.
 * An exchange attribute is a per-request map entry that lets filters pass data to each other.
 */
public final class GatewayAttributes {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String REQUEST_ID_ATTR = "smartroute.requestId";
    public static final String USER_ID_ATTR = "smartroute.userId";

    /** Client supplied ids are only accepted in this safe format (prevents log/header injection). */
    private static final Pattern VALID_REQUEST_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private GatewayAttributes() {
    }

    /** Returns the request id of this exchange, creating (and storing) it on first use. */
    public static String ensureRequestId(ServerWebExchange exchange) {
        String existing = exchange.getAttribute(REQUEST_ID_ATTR);
        if (existing != null) {
            return existing;
        }
        String header = exchange.getRequest().getHeaders().getFirst(REQUEST_ID_HEADER);
        String id = (header != null && VALID_REQUEST_ID.matcher(header).matches())
                ? header
                : UUID.randomUUID().toString();
        exchange.getAttributes().put(REQUEST_ID_ATTR, id);
        return id;
    }
}
