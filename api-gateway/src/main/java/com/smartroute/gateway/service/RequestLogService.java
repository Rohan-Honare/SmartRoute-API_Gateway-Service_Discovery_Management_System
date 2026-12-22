package com.smartroute.gateway.service;

import com.smartroute.gateway.entity.AuditLog;
import com.smartroute.gateway.repository.AuditLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.Instant;
import java.util.regex.Pattern;

/**
 * Persists request log rows without blocking the Netty event loop (JPA is blocking, so the save
 * runs on {@code Schedulers.boundedElastic()}), and deletes old rows on a schedule.
 */
@Service
public class RequestLogService {

    private static final Logger log = LoggerFactory.getLogger(RequestLogService.class);

    private static final Pattern NUMERIC_SEGMENT = Pattern.compile("\\d+");
    private static final Pattern UUID_SEGMENT = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private final AuditLogRepository repository;
    private final int retentionDays;

    public RequestLogService(AuditLogRepository repository,
                             @Value("${smartroute.monitoring.log-retention-days:14}") int retentionDays) {
        this.repository = repository;
        this.retentionDays = Math.max(1, retentionDays);
    }

    /** Fire and forget: a failure is logged and never reaches the caller. */
    public void saveAsync(AuditLog entry) {
        Mono.<Void>fromRunnable(() -> repository.save(entry))
                .subscribeOn(Schedulers.boundedElastic())
                .subscribe(unused -> {
                }, ex -> log.warn("Could not save request log: {}", ex.toString()));
    }

    /** Replaces numeric and UUID path segments with {id}, e.g. /api/products/5 becomes /api/products/{id}. */
    public static String normalizeEndpoint(String path) {
        if (path == null || path.isEmpty()) {
            return "";
        }
        String[] segments = path.split("/", -1);
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < segments.length; i++) {
            String segment = segments[i];
            if (i > 0) {
                result.append('/');
            }
            if (NUMERIC_SEGMENT.matcher(segment).matches() || UUID_SEGMENT.matcher(segment).matches()) {
                result.append("{id}");
            } else {
                result.append(segment);
            }
        }
        return result.toString();
    }

    /** Retention cleanup (LOG_RETENTION_DAYS). Runs one minute after start and then every 6 hours. */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT6H")
    public void purgeOldLogs() {
        try {
            Instant cutoff = Instant.now().minus(Duration.ofDays(retentionDays));
            int deleted = repository.deleteOlderThan(cutoff);
            log.info("Retention cleanup removed {} audit log rows older than {} days", deleted, retentionDays);
        } catch (Exception ex) {
            log.warn("Retention cleanup failed: {}", ex.toString());
        }
    }
}
