package fpt.sportcentermanagement.modules.support.dto;

import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateSupportRequestStatus(
        @NotNull SupportRequestStatus status,
        @Size(max = 10000) String resolution,
        Long assignedStaffId
) {
    public UpdateSupportRequestStatus(SupportRequestStatus status, String resolution) {
        this(status, resolution, null);
    }
}
