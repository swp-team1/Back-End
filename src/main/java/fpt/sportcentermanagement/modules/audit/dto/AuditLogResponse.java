package fpt.sportcentermanagement.modules.audit.dto;

import fpt.sportcentermanagement.modules.audit.entity.AuditLog;

import java.time.Instant;
import java.util.Map;

public record AuditLogResponse(
        Long id,
        Long actorId,
        String actorEmail,
        String actorName,
        String action,
        String entityType,
        Long entityId,
        Map<String, Object> oldData,
        Map<String, Object> newData,
        Instant createdAt
) {
    public static AuditLogResponse from(AuditLog log) {
        var actor = log.getActor();
        return new AuditLogResponse(
                log.getId(),
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : null,
                actor != null ? actor.getFullName() : null,
                log.getAction(),
                log.getEntityType(),
                log.getEntityId(),
                log.getOldData(),
                log.getNewData(),
                log.getCreatedAt()
        );
    }
}
