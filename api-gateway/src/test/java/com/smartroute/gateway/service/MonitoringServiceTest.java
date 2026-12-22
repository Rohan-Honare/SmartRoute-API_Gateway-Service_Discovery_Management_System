package com.smartroute.gateway.service;

import com.smartroute.gateway.dto.ServiceStat;
import com.smartroute.gateway.dto.StatusCodeCount;
import com.smartroute.gateway.dto.SummaryResponse;
import com.smartroute.gateway.dto.TopEndpoint;
import com.smartroute.gateway.dto.TrafficPoint;
import com.smartroute.gateway.repository.AuditLogRepository;
import com.smartroute.gateway.repository.RequestSample;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MonitoringServiceTest {

    @Mock
    private AuditLogRepository repository;

    @Mock
    private EurekaRegistryService eurekaRegistryService;

    private static RequestSample sample(String time, int status, long ms, String service, String method,
                                        String endpoint) {
        return new RequestSample(Instant.parse(time), status, ms, service, method, endpoint);
    }

    @Test
    void trafficFillsEmptyBucketsAndAggregates() {
        List<RequestSample> samples = List.of(
                sample("2026-12-18T00:10:00Z", 200, 100, "product-service", "GET", "/api/products"),
                sample("2026-12-18T00:50:00Z", 500, 300, "product-service", "GET", "/api/products"),
                sample("2026-12-18T02:15:00Z", 404, 50, "order-service", "GET", "/api/orders/{id}"));

        List<TrafficPoint> points = MonitoringService.buildTraffic(samples,
                Instant.parse("2026-12-18T00:00:00Z"), Instant.parse("2026-12-18T03:30:00Z"), 60);

        assertThat(points).hasSize(4);
        assertThat(points.get(0).bucket()).isEqualTo(Instant.parse("2026-12-18T00:00:00Z"));
        assertThat(points.get(0).requests()).isEqualTo(2);
        assertThat(points.get(0).errors()).isEqualTo(1);
        assertThat(points.get(0).avgResponseMs()).isEqualTo(200.0);
        assertThat(points.get(1).requests()).isZero();
        assertThat(points.get(1).avgResponseMs()).isZero();
        assertThat(points.get(2).requests()).isEqualTo(1);
        assertThat(points.get(2).errors()).isEqualTo(1);
        assertThat(points.get(3).requests()).isZero();
    }

    @Test
    void percentileUsesNearestRank() {
        List<Long> hundred = new ArrayList<>();
        for (long i = 1; i <= 100; i++) {
            hundred.add(i);
        }
        assertThat(MonitoringService.percentile(hundred, 95.0)).isEqualTo(95L);

        List<Long> twenty = new ArrayList<>();
        for (long i = 1; i <= 20; i++) {
            twenty.add(i * 10);
        }
        assertThat(MonitoringService.percentile(twenty, 95.0)).isEqualTo(190L);
        assertThat(MonitoringService.percentile(List.of(), 95.0)).isZero();
    }

    @Test
    void summaryComputesErrorRateAndPercentile() {
        List<RequestSample> samples = List.of(
                sample("2026-12-18T01:00:00Z", 200, 10, "product-service", "GET", "/api/products"),
                sample("2026-12-18T01:01:00Z", 200, 20, "product-service", "GET", "/api/products"),
                sample("2026-12-18T01:02:00Z", 404, 30, "order-service", "GET", "/api/orders/{id}"),
                sample("2026-12-18T01:03:00Z", 500, 400, "order-service", "POST", "/api/orders"));
        when(repository.findSamplesSince(any(Instant.class))).thenReturn(samples);
        when(eurekaRegistryService.getServicesOverview()).thenReturn(reactor.core.publisher.Mono.just(
                new com.smartroute.gateway.dto.ServicesResponse(Instant.now(), true, List.of(
                        new com.smartroute.gateway.dto.ServiceStatusDto("a", "UP", 2, 2, Instant.now(), List.of()),
                        new com.smartroute.gateway.dto.ServiceStatusDto("b", "OFFLINE", 0, 0, null, List.of())))));

        MonitoringService service = new MonitoringService(repository, eurekaRegistryService);
        SummaryResponse summary = service.summary(24).block();

        assertThat(summary).isNotNull();
        assertThat(summary.totalRequests()).isEqualTo(4);
        assertThat(summary.errorRequests()).isEqualTo(2);
        assertThat(summary.errorRate()).isEqualTo(50.0);
        assertThat(summary.avgResponseMs()).isEqualTo(115.0);
        assertThat(summary.p95ResponseMs()).isEqualTo(400L);
        assertThat(summary.maxResponseMs()).isEqualTo(400L);
        assertThat(summary.services().total()).isEqualTo(2);
        assertThat(summary.services().up()).isEqualTo(1);
        assertThat(summary.services().offline()).isEqualTo(1);
        assertThat(summary.instances().total()).isEqualTo(2);
        assertThat(summary.instances().up()).isEqualTo(2);
    }

    @Test
    void emptyDataGivesZeros() {
        SummaryResponse summary = MonitoringService.buildSummary(List.of(),
                new com.smartroute.gateway.dto.ServicesResponse(Instant.now(), false, List.of()), 24, Instant.now());
        assertThat(summary.totalRequests()).isZero();
        assertThat(summary.errorRate()).isZero();
        assertThat(summary.avgResponseMs()).isZero();
        assertThat(summary.p95ResponseMs()).isZero();
        assertThat(summary.maxResponseMs()).isZero();

        assertThat(MonitoringService.buildServiceStats(List.of())).isEmpty();
        assertThat(MonitoringService.buildTopEndpoints(List.of(), 10, "requests")).isEmpty();
        List<StatusCodeCount> codes = MonitoringService.buildStatusCodes(List.of());
        assertThat(codes).hasSize(4);
        assertThat(codes).allMatch(c -> c.count() == 0);
    }

    @Test
    void statusCodesGroupCorrectly() {
        List<RequestSample> samples = List.of(
                sample("2026-12-18T01:00:00Z", 200, 1, "s", "GET", "/a"),
                sample("2026-12-18T01:00:00Z", 201, 1, "s", "GET", "/a"),
                sample("2026-12-18T01:00:00Z", 302, 1, "s", "GET", "/a"),
                sample("2026-12-18T01:00:00Z", 429, 1, "s", "GET", "/a"),
                sample("2026-12-18T01:00:00Z", 503, 1, "s", "GET", "/a"));
        List<StatusCodeCount> codes = MonitoringService.buildStatusCodes(samples);
        assertThat(codes).extracting(StatusCodeCount::group).containsExactly("2xx", "3xx", "4xx", "5xx");
        assertThat(codes).extracting(StatusCodeCount::count).containsExactly(2L, 1L, 1L, 1L);
    }

    @Test
    void serviceStatsAndTopEndpoints() {
        List<RequestSample> samples = List.of(
                sample("2026-12-18T01:00:00Z", 200, 10, "product-service", "GET", "/api/products"),
                sample("2026-12-18T01:00:00Z", 200, 30, "product-service", "GET", "/api/products"),
                sample("2026-12-18T01:00:00Z", 500, 900, "order-service", "POST", "/api/orders"),
                sample("2026-12-18T01:00:00Z", 200, 5, null, "GET", "/api/other"));

        List<ServiceStat> stats = MonitoringService.buildServiceStats(samples);
        assertThat(stats.get(0).service()).isEqualTo("product-service");
        assertThat(stats.get(0).requests()).isEqualTo(2);
        assertThat(stats.get(0).avgResponseMs()).isEqualTo(20.0);
        assertThat(stats.get(0).maxResponseMs()).isEqualTo(30L);
        assertThat(stats).extracting(ServiceStat::service).contains("order-service", "unknown");

        List<TopEndpoint> busiest = MonitoringService.buildTopEndpoints(samples, 2, "requests");
        assertThat(busiest).hasSize(2);
        assertThat(busiest.get(0).endpoint()).isEqualTo("/api/products");

        List<TopEndpoint> slowest = MonitoringService.buildTopEndpoints(samples, 1, "slowest");
        assertThat(slowest).hasSize(1);
        assertThat(slowest.get(0).endpoint()).isEqualTo("/api/orders");
        assertThat(slowest.get(0).errors()).isEqualTo(1);
    }

    @Test
    void endpointNormalizationReplacesIdsAndUuids() {
        assertThat(RequestLogService.normalizeEndpoint("/api/products/5")).isEqualTo("/api/products/{id}");
        assertThat(RequestLogService.normalizeEndpoint("/api/orders/12/cancel")).isEqualTo("/api/orders/{id}/cancel");
        assertThat(RequestLogService.normalizeEndpoint("/api/x/123e4567-e89b-12d3-a456-426614174000"))
                .isEqualTo("/api/x/{id}");
        assertThat(RequestLogService.normalizeEndpoint("/api/products")).isEqualTo("/api/products");
    }
}
