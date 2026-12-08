package fpt.sportcentermanagement.modules.support.dto;

import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import fpt.sportcentermanagement.modules.support.entity.SupportRequest;

import java.time.Instant;

public record SupportRequestResponse(
        Long id,
        Long memberId,
        String memberName,
        String subject,
        String description,
        SupportRequestStatus status,
        String resolution,
        Long handledById,
        Instant createdAt,
        Instant updatedAt
) {
    public static SupportRequestResponse from(SupportRequest request) {
        return new SupportRequestResponse(
                request.getId(),
                request.getMember().getId(),
                request.getMember().getFullName(),
                request.getSubject(),
                request.getDescription(),
                request.getStatus(),
                request.getResolution(),
                request.getHandledBy() == null ? null : request.getHandledBy().getId(),
                request.getCreatedAt(),
                request.getUpdatedAt()
        );
    }
}
