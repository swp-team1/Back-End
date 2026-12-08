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
        String category,
        String priority,
        SupportRequestStatus status,
        String resolution,
        Long handledById,
        Long assignedStaffId,
        String assignedStaffName,
        Instant createdAt,
        Instant updatedAt
) {
    public static SupportRequestResponse from(SupportRequest request) {
        var staff = request.getHandledBy();
        return new SupportRequestResponse(
                request.getId(),
                request.getMember().getId(),
                request.getMember().getFullName(),
                request.getSubject(),
                request.getDescription(),
                request.getCategory() != null ? request.getCategory() : "GENERAL",
                request.getPriority() != null ? request.getPriority() : "MEDIUM",
                request.getStatus(),
                request.getResolution(),
                staff == null ? null : staff.getId(),
                staff == null ? null : staff.getId(),
                staff == null ? null : staff.getFullName(),
                request.getCreatedAt(),
                request.getUpdatedAt()
        );
    }
}
