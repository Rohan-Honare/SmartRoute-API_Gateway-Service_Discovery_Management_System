package com.smartroute.gateway.repository;

import com.smartroute.gateway.entity.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Data access for {@link AuditLog}. {@link JpaSpecificationExecutor} gives us the dynamic
 * filtering (method, status, service, search, date range) used by the logs endpoint.
 */
public interface AuditLogRepository extends JpaRepository<AuditLog, Long>, JpaSpecificationExecutor<AuditLog> {

    /** Projection query: statistics are aggregated in Java from these light rows. */
    @Query("select new com.smartroute.gateway.repository.RequestSample("
            + "a.createdAt, a.status, a.durationMs, a.serviceId, a.method, a.endpoint) "
            + "from AuditLog a where a.createdAt >= :since")
    List<RequestSample> findSamplesSince(@Param("since") Instant since);

    /** Retention cleanup, returns the number of deleted rows. */
    @Modifying
    @Transactional
    @Query("delete from AuditLog a where a.createdAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
