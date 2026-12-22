package com.smartroute.gateway.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartroute.gateway.dto.InstanceDto;
import com.smartroute.gateway.dto.ServiceStatusDto;
import com.smartroute.gateway.dto.ServicesResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reads the service registry from the Eureka REST API and checks the health of every instance.
 *
 * <p>A scheduled task polls Eureka every 5 seconds and remembers when each service was last seen,
 * so a service that stopped is reported as OFFLINE instead of silently vanishing.
 * Health calls run in parallel with a short timeout.</p>
 */
@Service
public class EurekaRegistryService {

    public static final String DISCOVERY_SERVICE_ID = "discovery-server";

    private static final Logger log = LoggerFactory.getLogger(EurekaRegistryService.class);

    private final WebClient webClient;
    private final String eurekaUrl;
    private final String eurekaHealthUrl;
    private final List<String> expectedServices;
    private final Duration healthTimeout;

    private final Map<String, Instant> lastSeen = new ConcurrentHashMap<>();
    /** 0 = unknown, 1 = reachable, 2 = unreachable; used to log only when the state changes. */
    private final AtomicInteger reachableState = new AtomicInteger(0);

    public EurekaRegistryService(@Qualifier("plainWebClient") WebClient webClient,
                                 @Value("${smartroute.monitoring.eureka-url}") String eurekaUrl,
                                 @Value("${smartroute.monitoring.eureka-health-url}") String eurekaHealthUrl,
                                 @Value("${smartroute.monitoring.expected-services}") String expectedServices,
                                 @Value("${smartroute.monitoring.health-timeout-ms:2000}") long healthTimeoutMs) {
        this.webClient = webClient;
        this.eurekaUrl = normalizeBaseUrl(eurekaUrl);
        this.eurekaHealthUrl = eurekaHealthUrl;
        this.expectedServices = Arrays.stream(expectedServices.split(","))
                .map(s -> s.trim().toLowerCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .toList();
        this.healthTimeout = Duration.ofMillis(healthTimeoutMs);
    }

    /** Result of one registry poll. */
    public record RegistrySnapshot(boolean reachable, Map<String, List<EurekaInstance>> services) {
    }

    /** Result of one health call. */
    record HealthResult(String status, Map<String, String> components, Long responseMs) {
    }

    // ------------------------------------------------------------------ polling

    @Scheduled(initialDelay = 5000, fixedDelay = 5000)
    public void refreshLastSeen() {
        fetchRegistry().subscribe(snapshot -> {
        }, ex -> log.debug("Eureka poll failed: {}", ex.toString()));
    }

    /** Polls Eureka. Never errors: an unreachable Eureka gives an empty snapshot with reachable=false. */
    public Mono<RegistrySnapshot> fetchRegistry() {
        return webClient.get()
                .uri(eurekaUrl + "/apps")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .timeout(Duration.ofSeconds(3))
                .map(root -> new RegistrySnapshot(true, parseApplications(root)))
                .doOnNext(snapshot -> {
                    Instant now = Instant.now();
                    snapshot.services().keySet().forEach(id -> lastSeen.put(id, now));
                    markReachable(true);
                })
                .onErrorResume(ex -> {
                    markReachable(false);
                    log.debug("Eureka registry poll failed: {}", ex.toString());
                    return Mono.just(new RegistrySnapshot(false, Map.of()));
                });
    }

    private void markReachable(boolean reachable) {
        int newState = reachable ? 1 : 2;
        int previous = reachableState.getAndSet(newState);
        if (previous != newState) {
            if (reachable) {
                log.info("Eureka registry is reachable at {}", eurekaUrl);
            } else {
                log.warn("Eureka registry is not reachable at {}", eurekaUrl);
            }
        }
    }

    // ------------------------------------------------------------------ overview

    public Mono<ServicesResponse> getServicesOverview() {
        return fetchRegistry().flatMap(this::buildOverview);
    }

    private Mono<ServicesResponse> buildOverview(RegistrySnapshot snapshot) {
        Instant now = Instant.now();
        Set<String> ids = new TreeSet<>(expectedServices);
        ids.addAll(snapshot.services().keySet());
        ids.addAll(lastSeen.keySet());
        ids.remove(DISCOVERY_SERVICE_ID);

        return Flux.fromIterable(ids)
                .flatMap(id -> buildService(id, snapshot.services().getOrDefault(id, List.of()), now))
                .mergeWith(probeDiscoveryServer())
                .collectList()
                .map(items -> {
                    items.sort(Comparator.comparing(ServiceStatusDto::serviceId));
                    return new ServicesResponse(now, snapshot.reachable(), items);
                });
    }

    private Mono<ServiceStatusDto> buildService(String serviceId, List<EurekaInstance> registered, Instant now) {
        return Flux.fromIterable(registered)
                .flatMap(this::probeInstance)
                .collectList()
                .map(instances -> {
                    instances.sort(Comparator.comparing(InstanceDto::instanceId));
                    int upCount = (int) instances.stream()
                            .filter(i -> "UP".equals(i.status()) && "UP".equals(i.healthStatus()))
                            .count();
                    String status = deriveServiceStatus(instances.size(), upCount);
                    Instant seen = instances.isEmpty() ? lastSeen.get(serviceId) : now;
                    return new ServiceStatusDto(serviceId, status, instances.size(), upCount, seen, instances);
                });
    }

    private Mono<InstanceDto> probeInstance(EurekaInstance instance) {
        return checkHealth(instance.healthCheckUrl()).map(health -> new InstanceDto(
                instance.instanceId(), instance.host(), instance.port(), instance.status(), health.status(),
                health.responseMs(), health.components(), instance.homePageUrl(), instance.healthCheckUrl(),
                instance.registeredAt(), instance.lastRenewalAt(), instance.renewalIntervalSeconds(),
                instance.leaseDurationSeconds()));
    }

    /** The discovery server does not register itself, so it is probed through EUREKA_HEALTH_URL. */
    private Mono<ServiceStatusDto> probeDiscoveryServer() {
        return checkHealth(eurekaHealthUrl).map(health -> {
            Instant now = Instant.now();
            boolean answered = !"UNREACHABLE".equals(health.status()) && !"UNKNOWN".equals(health.status());
            if (!answered) {
                return new ServiceStatusDto(DISCOVERY_SERVICE_ID, "OFFLINE", 0, 0,
                        lastSeen.get(DISCOVERY_SERVICE_ID), List.of());
            }
            lastSeen.put(DISCOVERY_SERVICE_ID, now);
            URI uri = URI.create(eurekaHealthUrl.trim());
            String host = uri.getHost() != null ? uri.getHost() : "localhost";
            int port = uri.getPort() > 0 ? uri.getPort() : 8761;
            String instanceStatus = "UP".equals(health.status()) ? "UP" : "DOWN";
            InstanceDto instance = new InstanceDto(DISCOVERY_SERVICE_ID + ":" + port, host, port,
                    instanceStatus, health.status(), health.responseMs(), health.components(),
                    uri.getScheme() + "://" + host + ":" + port + "/", eurekaHealthUrl, null, null, 0, 0);
            int up = "UP".equals(instanceStatus) ? 1 : 0;
            return new ServiceStatusDto(DISCOVERY_SERVICE_ID, deriveServiceStatus(1, up), 1, up, now,
                    List.of(instance));
        });
    }

    // ------------------------------------------------------------------ health calls

    Mono<HealthResult> checkHealth(String url) {
        if (url == null || url.isBlank()) {
            return Mono.just(new HealthResult("UNKNOWN", Map.of(), null));
        }
        return Mono.defer(() -> {
            long start = System.nanoTime();
            URI uri;
            try {
                uri = URI.create(url.trim());
            } catch (IllegalArgumentException ex) {
                return Mono.just(new HealthResult("UNKNOWN", Map.of(), null));
            }
            return webClient.get()
                    .uri(uri)
                    .accept(MediaType.APPLICATION_JSON)
                    .exchangeToMono(this::toHealthResult)
                    .timeout(healthTimeout)
                    .map(h -> new HealthResult(h.status(), h.components(), elapsedMs(start)))
                    .onErrorResume(ex -> Mono.just(new HealthResult("UNREACHABLE", Map.of(), elapsedMs(start))));
        });
    }

    private Mono<HealthResult> toHealthResult(ClientResponse response) {
        boolean httpOk = response.statusCode().is2xxSuccessful();
        HealthResult fallback = new HealthResult(httpOk ? "UP" : "DOWN", Map.of(), null);
        return response.bodyToMono(JsonNode.class)
                .map(body -> parseHealthBody(body, httpOk))
                .defaultIfEmpty(fallback)
                .onErrorReturn(fallback);
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    // ------------------------------------------------------------------ pure parsing helpers

    static HealthResult parseHealthBody(JsonNode body, boolean httpOk) {
        String raw = text(body, "status");
        String status = raw.isEmpty() ? (httpOk ? "UP" : "DOWN") : normalizeHealth(raw);
        Map<String, String> components = new LinkedHashMap<>();
        JsonNode comps = body.path("components");
        Iterator<String> names = comps.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            components.put(name, normalizeHealth(text(comps.path(name), "status")));
        }
        return new HealthResult(status, components, null);
    }

    static String normalizeHealth(String raw) {
        String value = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "UP" -> "UP";
            case "DOWN", "OUT_OF_SERVICE" -> "DOWN";
            default -> "UNKNOWN";
        };
    }

    /** UP: all instances up, DEGRADED: some up, DOWN: registered but none up, OFFLINE: none registered. */
    static String deriveServiceStatus(int instanceCount, int upCount) {
        if (instanceCount == 0) {
            return "OFFLINE";
        }
        if (upCount >= instanceCount) {
            return "UP";
        }
        return upCount > 0 ? "DEGRADED" : "DOWN";
    }

    /** Parses the Eureka {@code /apps} document; tolerates single objects where arrays are expected. */
    static Map<String, List<EurekaInstance>> parseApplications(JsonNode root) {
        Map<String, List<EurekaInstance>> result = new TreeMap<>();
        for (JsonNode app : asList(root.path("applications").path("application"))) {
            String serviceId = text(app, "name").toLowerCase(Locale.ROOT);
            if (serviceId.isEmpty()) {
                continue;
            }
            for (JsonNode node : asList(app.path("instance"))) {
                result.computeIfAbsent(serviceId, k -> new ArrayList<>()).add(parseInstance(serviceId, node));
            }
        }
        return result;
    }

    private static EurekaInstance parseInstance(String serviceId, JsonNode node) {
        String host = text(node, "hostName");
        if (host.isEmpty()) {
            host = text(node, "ipAddr");
        }
        JsonNode portNode = node.path("port");
        int port = portNode.isObject() ? portNode.path("$").asInt(0) : portNode.asInt(0);
        String instanceId = text(node, "instanceId");
        if (instanceId.isEmpty()) {
            instanceId = serviceId + ":" + port;
        }
        String status = text(node, "status").toUpperCase(Locale.ROOT);
        if (status.isEmpty()) {
            status = "UNKNOWN";
        }
        JsonNode lease = node.path("leaseInfo");
        return new EurekaInstance(serviceId, instanceId, host, port, status,
                text(node, "homePageUrl"), text(node, "healthCheckUrl"),
                instantOrNull(lease.path("registrationTimestamp").asLong(0)),
                instantOrNull(lease.path("lastRenewalTimestamp").asLong(0)),
                lease.path("renewalIntervalInSecs").asInt(30),
                lease.path("durationInSecs").asInt(90));
    }

    private static List<JsonNode> asList(JsonNode node) {
        List<JsonNode> list = new ArrayList<>();
        if (node == null || node.isMissingNode() || node.isNull()) {
            return list;
        }
        if (node.isArray()) {
            node.forEach(list::add);
        } else if (node.isObject()) {
            list.add(node);
        }
        return list;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return "";
        }
        return value.asText("");
    }

    private static Instant instantOrNull(long epochMillis) {
        return epochMillis > 0 ? Instant.ofEpochMilli(epochMillis) : null;
    }

    private static String normalizeBaseUrl(String url) {
        String first = url.split(",")[0].trim();
        return first.endsWith("/") ? first.substring(0, first.length() - 1) : first;
    }
}
