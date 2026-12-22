package com.smartroute.gateway.service;

import com.smartroute.gateway.dto.AuditLogResponse;
import com.smartroute.gateway.dto.LogQuery;
import com.smartroute.gateway.dto.PageResponse;
import com.smartroute.gateway.dto.ServiceStat;
import com.smartroute.gateway.dto.ServicesResponse;
import com.smartroute.gateway.dto.StatusCodeCount;
import com.smartroute.gateway.dto.SummaryResponse;
import com.smartroute.gateway.dto.TopEndpoint;
import com.smartroute.gateway.dto.TrafficPoint;
import com.smartroute.gateway.entity.AuditLog;
import com.smartroute.gateway.repository.AuditLogRepository;
import com.smartroute.gateway.repository.RequestSample;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Builds the numbers shown on the admin monitoring pages. The database only returns light
 * projection rows; counting, bucketing, averages and percentiles are done here in Java.
 * Blocking JPA calls run on {@code Schedulers.boundedElastic()} so the event loop stays free.
 */
@Service
public class MonitoringService {

    private final AuditLogRepository repository;
    private final EurekaRegistryService eurekaRegistryService;

    public MonitoringService(AuditLogRepository repository, EurekaRegistryService eurekaRegistryService) {
        this.repository = repository;
        this.eurekaRegistryService = eurekaRegistryService;
    }

    // ------------------------------------------------------------------ public API

    public Mono<ServicesResponse> services() {
        return eurekaRegistryService.getServicesOverview();
    }

    public Mono<SummaryResponse> summary(int hours) {
        return Mono.zip(loadSamples(hours), eurekaRegistryService.getServicesOverview())
                .map(tuple -> buildSummary(tuple.getT1(), tuple.getT2(), hours, Instant.now()));
    }

    public Mono<List<TrafficPoint>> traffic(int hours, int intervalMinutes) {
        return loadSamples(hours).map(samples -> {
            Instant now = Instant.now();
            return buildTraffic(samples, now.minus(Duration.ofHours(hours)), now, intervalMinutes);
        });
    }

    public Mono<List<ServiceStat>> serviceStats(int hours) {
        return loadSamples(hours).map(MonitoringService::buildServiceStats);
    }

    public Mono<List<StatusCodeCount>> statusCodes(int hours) {
        return loadSamples(hours).map(MonitoringService::buildStatusCodes);
    }

    public Mono<List<TopEndpoint>> topEndpoints(int hours, int limit, String sort) {
        return loadSamples(hours).map(samples -> buildTopEndpoints(samples, limit, sort));
    }

    public Mono<PageResponse<AuditLogResponse>> searchLogs(LogQuery query) {
        return Mono.fromCallable(() -> {
            PageRequest pageable = PageRequest.of(query.page(), query.size(),
                    Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
            Page<AuditLog> page = repository.findAll(buildSpecification(query), pageable);
            List<AuditLogResponse> content = page.getContent().stream().map(AuditLogResponse::from).toList();
            return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(),
                    page.getTotalPages(), page.isFirst(), page.isLast());
        }).subscribeOn(Schedulers.boundedElastic());
    }

    // ------------------------------------------------------------------ data loading

    private Mono<List<RequestSample>> loadSamples(int hours) {
        Instant since = Instant.now().minus(Duration.ofHours(hours));
        return Mono.fromCallable(() -> repository.findSamplesSince(since))
                .subscribeOn(Schedulers.boundedElastic());
    }

    private static Specification<AuditLog> buildSpecification(LogQuery q) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (q.method() != null) {
                predicates.add(cb.equal(root.<String>get("method"), q.method()));
            }
            if (q.status() != null) {
                predicates.add(cb.equal(root.<Integer>get("status"), q.status()));
            }
            if (q.statusGroup() != null) {
                int base = (q.statusGroup().charAt(0) - '0') * 100;
                predicates.add(cb.between(root.<Integer>get("status"), base, base + 99));
            }
            if (q.service() != null) {
                predicates.add(cb.equal(cb.lower(root.<String>get("serviceId")), q.service().toLowerCase(Locale.ROOT)));
            }
            if (q.search() != null) {
                String like = "%" + q.search().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.<String>get("path")), like),
                        cb.like(cb.lower(root.<String>get("userId")), like),
                        cb.like(cb.lower(root.<String>get("clientIp")), like)));
            }
            if (q.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<Instant>get("createdAt"), q.from()));
            }
            if (q.to() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<Instant>get("createdAt"), q.to()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // ------------------------------------------------------------------ pure calculations

    /** Mutable counter for one group of requests. */
    private static final class Acc {
        long requests;
        long errors;
        long totalMs;
        long maxMs;

        void add(RequestSample sample) {
            requests++;
            if (statusOf(sample) >= 400) {
                errors++;
            }
            long duration = durationOf(sample);
            totalMs += duration;
            if (duration > maxMs) {
                maxMs = duration;
            }
        }

        double rawAvg() {
            return requests == 0 ? 0.0 : totalMs / (double) requests;
        }

        double avg() {
            return round(rawAvg(), 1);
        }

        double errorRate() {
            return requests == 0 ? 0.0 : round(errors * 100.0 / requests, 2);
        }
    }

    private record EndpointKey(String method, String endpoint) {
    }

    static SummaryResponse buildSummary(List<RequestSample> samples, ServicesResponse overview,
                                        int hours, Instant now) {
        Acc total = new Acc();
        List<Long> durations = new ArrayList<>(samples.size());
        for (RequestSample sample : samples) {
            total.add(sample);
            durations.add(durationOf(sample));
        }
        durations.sort(Long::compare);

        int up = 0;
        int degraded = 0;
        int down = 0;
        int offline = 0;
        int instanceTotal = 0;
        int instanceUp = 0;
        for (var service : overview.services()) {
            switch (service.status()) {
                case "UP" -> up++;
                case "DEGRADED" -> degraded++;
                case "DOWN" -> down++;
                default -> offline++;
            }
            instanceTotal += service.instanceCount();
            instanceUp += service.upCount();
        }
        return new SummaryResponse(now, hours, total.requests, total.errors, total.errorRate(), total.avg(),
                percentile(durations, 95.0), total.maxMs,
                new SummaryResponse.ServiceCounts(overview.services().size(), up, degraded, down, offline),
                new SummaryResponse.InstanceCounts(instanceTotal, instanceUp));
    }

    /** Nearest-rank percentile of an ascending list; 0 for an empty list. */
    static long percentile(List<Long> sortedAscending, double percent) {
        if (sortedAscending.isEmpty()) {
            return 0L;
        }
        int rank = (int) Math.ceil(percent / 100.0 * sortedAscending.size());
        int index = Math.min(sortedAscending.size() - 1, Math.max(0, rank - 1));
        return sortedAscending.get(index);
    }

    /** Fixed size time buckets from {@code from} to {@code to}; empty buckets are filled with zeros. */
    static List<TrafficPoint> buildTraffic(List<RequestSample> samples, Instant from, Instant to,
                                           int intervalMinutes) {
        long bucketMs = intervalMinutes * 60_000L;
        long start = Math.floorDiv(from.toEpochMilli(), bucketMs) * bucketMs;
        long end = Math.floorDiv(to.toEpochMilli(), bucketMs) * bucketMs;
        Map<Long, Acc> buckets = new TreeMap<>();
        for (long t = start; t <= end; t += bucketMs) {
            buckets.put(t, new Acc());
        }
        for (RequestSample sample : samples) {
            if (sample.createdAt() == null) {
                continue;
            }
            long key = Math.floorDiv(sample.createdAt().toEpochMilli(), bucketMs) * bucketMs;
            Acc acc = buckets.get(key);
            if (acc != null) {
                acc.add(sample);
            }
        }
        List<TrafficPoint> points = new ArrayList<>(buckets.size());
        for (Map.Entry<Long, Acc> entry : buckets.entrySet()) {
            Acc acc = entry.getValue();
            points.add(new TrafficPoint(Instant.ofEpochMilli(entry.getKey()), acc.requests, acc.errors, acc.avg()));
        }
        return points;
    }

    static List<ServiceStat> buildServiceStats(List<RequestSample> samples) {
        Map<String, Acc> groups = new LinkedHashMap<>();
        for (RequestSample sample : samples) {
            String service = sample.serviceId() == null || sample.serviceId().isBlank() ? "unknown" : sample.serviceId();
            groups.computeIfAbsent(service, k -> new Acc()).add(sample);
        }
        List<ServiceStat> stats = new ArrayList<>();
        for (Map.Entry<String, Acc> entry : groups.entrySet()) {
            Acc acc = entry.getValue();
            stats.add(new ServiceStat(entry.getKey(), acc.requests, acc.errors, acc.errorRate(), acc.avg(), acc.maxMs));
        }
        stats.sort(Comparator.comparingLong(ServiceStat::requests).reversed()
                .thenComparing(ServiceStat::service));
        return stats;
    }

    static List<StatusCodeCount> buildStatusCodes(List<RequestSample> samples) {
        long c2 = 0;
        long c3 = 0;
        long c4 = 0;
        long c5 = 0;
        for (RequestSample sample : samples) {
            int status = statusOf(sample);
            if (status >= 200 && status < 300) {
                c2++;
            } else if (status >= 300 && status < 400) {
                c3++;
            } else if (status >= 400 && status < 500) {
                c4++;
            } else if (status >= 500 && status < 600) {
                c5++;
            }
        }
        return List.of(new StatusCodeCount("2xx", c2), new StatusCodeCount("3xx", c3),
                new StatusCodeCount("4xx", c4), new StatusCodeCount("5xx", c5));
    }

    static List<TopEndpoint> buildTopEndpoints(List<RequestSample> samples, int limit, String sort) {
        Map<EndpointKey, Acc> groups = new LinkedHashMap<>();
        for (RequestSample sample : samples) {
            EndpointKey key = new EndpointKey(
                    sample.method() == null ? "" : sample.method(),
                    sample.endpoint() == null ? "" : sample.endpoint());
            groups.computeIfAbsent(key, k -> new Acc()).add(sample);
        }
        List<Map.Entry<EndpointKey, Acc>> entries = new ArrayList<>(groups.entrySet());
        Comparator<Map.Entry<EndpointKey, Acc>> byRequests =
                Comparator.comparingLong((Map.Entry<EndpointKey, Acc> e) -> e.getValue().requests).reversed();
        Comparator<Map.Entry<EndpointKey, Acc>> bySlowest =
                Comparator.comparingDouble((Map.Entry<EndpointKey, Acc> e) -> e.getValue().rawAvg()).reversed();
        entries.sort("slowest".equals(sort) ? bySlowest.thenComparing(byRequests) : byRequests.thenComparing(bySlowest));

        List<TopEndpoint> result = new ArrayList<>();
        for (Map.Entry<EndpointKey, Acc> entry : entries) {
            if (result.size() >= limit) {
                break;
            }
            Acc acc = entry.getValue();
            result.add(new TopEndpoint(entry.getKey().method(), entry.getKey().endpoint(),
                    acc.requests, acc.errors, acc.avg()));
        }
        return result;
    }

    private static int statusOf(RequestSample sample) {
        return sample.status() == null ? 0 : sample.status();
    }

    private static long durationOf(RequestSample sample) {
        return sample.durationMs() == null ? 0L : sample.durationMs();
    }

    private static double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }
}
