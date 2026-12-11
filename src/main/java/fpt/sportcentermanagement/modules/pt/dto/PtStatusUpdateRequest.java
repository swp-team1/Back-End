package fpt.sportcentermanagement.modules.pt.dto;

import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PtStatusUpdateRequest(
        @NotNull PtBookingStatus status,
        @Size(max = 500) String notes
) {
}
