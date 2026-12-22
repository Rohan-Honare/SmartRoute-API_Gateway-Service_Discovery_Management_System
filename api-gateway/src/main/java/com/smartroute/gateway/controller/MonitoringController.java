package com.smartroute.gateway.controller;

import com.smartroute.gateway.dto.AuditLogResponse;
import com.smartroute.gateway.dto.LogQuery;
import com.smartroute.gateway.dto.PageResponse;
import com.smartroute.gateway.dto.ServiceStat;
import com.smartroute.gateway.dto.ServicesResponse;
import com.smartroute.gateway.dto.StatusCodeCount;
import com.smartroute.gateway.dto.SummaryResponse;
import com.smartroute.gateway.dto.TopEndpoint;
import com.smartroute.gateway.dto.TrafficPoint;
import com.smartroute.gateway.service.MonitoringService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Monitoring API of the gateway (ADMIN only, enforced in SecurityConfig).
 * These are normal controller endpoints served by the gateway itself, not proxied routes:
 * annotated controllers are matched before gateway routes. Query parameters are validated
 * and invalid values answer 400.
 */
@RestController
@RequestMapping("/api/admin/monitoring")
public class MonitoringController {

    private static final int MAX_HOURS = 168;
    private static final Set<String> STATUS_GROUPS = Set.of("2xx", "3xx", "4xx", "5xx");
    private static final Pattern METHOD_PATTERN = Pattern.compile("[A-Z]{3,10}");

    private final MonitoringService monitoringService;

    public MonitoringController(MonitoringService monitoringService) {
        this.monitoringService = monitoringService;
    }

    @GetMapping("/services")
    public Mono<ServicesResponse> services() {
        return monitoringService.services();
    }

    @GetMapping("/summary")
    public Mono<SummaryResponse> summary(@RequestParam(name = "hours", defaultValue = "24") int hours) {
        checkRange("hours", hours, 1, MAX_HOURS);
        return monitoringService.summary(hours);
    }

    @GetMapping("/traffic")
    public Mono<java.util.List<TrafficPoint>> traffic(
            @RequestParam(name = "hours", defaultValue = "24") int hours,
            @RequestParam(name = "intervalMinutes", defaultValue = "60") int intervalMinutes) {
        checkRange("hours", hours, 1, MAX_HOURS);
        checkRange("intervalMinutes", intervalMinutes, 1, 1440);
        return monitoringService.traffic(hours, intervalMinutes);
    }

    @GetMapping("/service-stats")
    public Mono<java.util.List<ServiceStat>> serviceStats(
            @RequestParam(name = "hours", defaultValue = "24") int hours) {
        checkRange("hours", hours, 1, MAX_HOURS);
        return monitoringService.serviceStats(hours);
    }

    @GetMapping("/status-codes")
    public Mono<java.util.List<StatusCodeCount>> statusCodes(
            @RequestParam(name = "hours", defaultValue = "24") int hours) {
        checkRange("hours", hours, 1, MAX_HOURS);
        return monitoringService.statusCodes(hours);
    }

    @GetMapping("/top-endpoints")
    public Mono<java.util.List<TopEndpoint>> topEndpoints(
            @RequestParam(name = "hours", defaultValue = "24") int hours,
            @RequestParam(name = "limit", defaultValue = "10") int limit,
            @RequestParam(name = "sort", defaultValue = "requests") String sort) {
        checkRange("hours", hours, 1, MAX_HOURS);
        checkRange("limit", limit, 1, 100);
        if (!"requests".equals(sort) && !"slowest".equals(sort)) {
            throw badRequest("sort must be 'requests' or 'slowest'");
        }
        return monitoringService.topEndpoints(hours, limit, sort);
    }

    @GetMapping("/logs")
    public Mono<PageResponse<AuditLogResponse>> logs(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "method", required = false) String method,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "statusGroup", required = false) String statusGroup,
            @RequestParam(name = "service", required = false) String service,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to) {
        checkRange("page", page, 0, 1_000_000);
        checkRange("size", size, 1, 100);

        String methodValue = blankToNull(method);
        if (methodValue != null) {
            methodValue = methodValue.toUpperCase(Locale.ROOT);
            if (!METHOD_PATTERN.matcher(methodValue).matches()) {
                throw badRequest("method is not a valid HTTP method");
            }
        }
        Integer statusValue = null;
        if (blankToNull(status) != null) {
            try {
                statusValue = Integer.valueOf(status.trim());
            } catch (NumberFormatException ex) {
                throw badRequest("status must be a number");
            }
            checkRange("status", statusValue, 100, 599);
        }
        String groupValue = blankToNull(statusGroup);
        if (groupValue != null) {
            groupValue = groupValue.toLowerCase(Locale.ROOT);
            if (!STATUS_GROUPS.contains(groupValue)) {
                throw badRequest("statusGroup must be one of 2xx, 3xx, 4xx, 5xx");
            }
        }
        String searchValue = blankToNull(search);
        if (searchValue != null && searchValue.length() > 100) {
            throw badRequest("search must be at most 100 characters");
        }
        Instant fromValue = parseInstant("from", from);
        Instant toValue = parseInstant("to", to);
        if (fromValue != null && toValue != null && fromValue.isAfter(toValue)) {
            throw badRequest("from must not be after to");
        }
        LogQuery query = new LogQuery(page, size, methodValue, statusValue, groupValue,
                blankToNull(service), searchValue, fromValue, toValue);
        return monitoringService.searchLogs(query);
    }

    // ------------------------------------------------------------------ helpers

    private static void checkRange(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw badRequest(name + " must be between " + min + " and " + max);
        }
    }

    private static Instant parseInstant(String name, String value) {
        String text = blankToNull(value);
        if (text == null) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException ex) {
            throw badRequest(name + " must be an ISO-8601 instant, for example 2026-12-18T05:00:00Z");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
