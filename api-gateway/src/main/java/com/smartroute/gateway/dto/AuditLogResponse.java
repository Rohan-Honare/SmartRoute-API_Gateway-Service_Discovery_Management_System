package com.smartroute.gateway.dto;

import com.smartroute.gateway.entity.AuditLog;

import java.time.Instant;

/** One row of the request log table as returned to the admin UI. */
public record AuditLogResponse(Long id, String requestId, String method, String path, String endpoint,
                               Integer status, Long durationMs, String service, String instance,
                               String clientIp, String userId, String errorMessage, Instant timestamp) {

    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(log.getId(), log.getRequestId(), log.getMethod(), log.getPath(),
                log.getEndpoint(), log.getStatus(), log.getDurationMs(), log.getServiceId(),
                log.getInstance(), log.getClientIp(), log.getUserId(), log.getErrorMessage(),
                log.getCreatedAt());
    }
}
