package com.smartroute.gateway.filter;

import com.smartroute.gateway.entity.AuditLog;
import com.smartroute.gateway.exception.ErrorStatusMapper;
import com.smartroute.gateway.service.RequestLogService;
import com.smartroute.gateway.util.ClientIpResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Records every proxied API request (method, path, status, duration, target service/instance,
 * client IP, user) into {@code audit_logs}.
 *
 * <p>It is a {@code WebFilter} with a very high precedence so it wraps the whole request, including
 * security rejections (401/403). Saving is asynchronous and can never fail the request.
 * Monitoring endpoints and CORS preflight requests are skipped.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestLoggingWebFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingWebFilter.class);
    private static final String MONITORING_BASE = "/api/admin/monitoring";

    private final RequestLogService requestLogService;

    public RequestLoggingWebFilter(RequestLogService requestLogService) {
        this.requestLogService = requestLogService;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        HttpMethod method = exchange.getRequest().getMethod();
        if (!shouldLog(path, method)) {
            return chain.filter(exchange);
        }
        String requestId = GatewayAttributes.ensureRequestId(exchange);
        exchange.getResponse().beforeCommit(() -> {
            exchange.getResponse().getHeaders().set(GatewayAttributes.REQUEST_ID_HEADER, requestId);
            return Mono.empty();
        });
        long startNanos = System.nanoTime();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        return chain.filter(exchange)
                .doOnError(failure::set)
                .doFinally(signal -> record(exchange, requestId, method.name(), path, startNanos, failure.get()));
    }

    private static boolean shouldLog(String path, HttpMethod method) {
        if (!path.startsWith("/api/")) {
            return false;
        }
        if (path.equals(MONITORING_BASE) || path.startsWith(MONITORING_BASE + "/")) {
            return false;
        }
        return method != null && !HttpMethod.OPTIONS.equals(method);
    }

    private void record(ServerWebExchange exchange, String requestId, String method, String path,
                        long startNanos, Throwable error) {
        try {
            int status = resolveStatus(exchange, error);
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;

            Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
            String serviceId = serviceIdOf(route);
            URI target = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
            String instance = instanceOf(target);
            String userId = exchange.getAttribute(GatewayAttributes.USER_ID_ATTR);

            AuditLog entry = new AuditLog();
            entry.setRequestId(requestId);
            entry.setMethod(truncate(method, 10));
            entry.setPath(truncate(path, 500));
            entry.setEndpoint(truncate(RequestLogService.normalizeEndpoint(path), 500));
            entry.setStatus(status);
            entry.setDurationMs(durationMs);
            entry.setServiceId(truncate(serviceId, 100));
            entry.setInstance(truncate(instance, 150));
            entry.setClientIp(ClientIpResolver.resolve(exchange.getRequest()));
            entry.setUserId(truncate(userId, 64));
            entry.setErrorMessage(truncate(errorMessageOf(status, error), 500));

            log.info("gateway {} {} -> {} via {} @ {} ({} ms)", method, path, status,
                    serviceId != null ? serviceId : "-", instance != null ? instance : "-", durationMs);
            requestLogService.saveAsync(entry);
        } catch (Exception ex) {
            log.warn("Could not record request log: {}", ex.toString());
        }
    }

    private static int resolveStatus(ServerWebExchange exchange, Throwable error) {
        if (error != null) {
            return ErrorStatusMapper.statusFor(error).value();
        }
        HttpStatusCode code = exchange.getResponse().getStatusCode();
        return code != null ? code.value() : 200;
    }

    private static String serviceIdOf(Route route) {
        if (route == null) {
            return null;
        }
        URI uri = route.getUri();
        if (uri != null && uri.getHost() != null) {
            return uri.getHost();
        }
        return route.getId();
    }

    /** After the load balancer filter the URL holds the chosen instance; before it, scheme is "lb". */
    private static String instanceOf(URI target) {
        if (target == null || target.getHost() == null || "lb".equals(target.getScheme())) {
            return null;
        }
        return target.getPort() > 0 ? target.getHost() + ":" + target.getPort() : target.getHost();
    }

    private static String errorMessageOf(int status, Throwable error) {
        if (status < 400) {
            return null;
        }
        if (error != null && error.getMessage() != null && !error.getMessage().isBlank()) {
            return error.getMessage();
        }
        HttpStatus resolved = HttpStatus.resolve(status);
        return resolved != null ? resolved.getReasonPhrase() : "HTTP " + status;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() > max ? value.substring(0, max) : value;
    }
}
