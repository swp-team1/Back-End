package fpt.sportcentermanagement.modules.pt.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;

public record PtStaffBookingRequest(
        @NotNull Long memberId,
        @NotNull Long coachId,
        @NotNull Long subscriptionId,
        @NotNull LocalDate bookingDate,
        @NotNull LocalTime startTime,
        @Size(max = 500) String notes
) {
}
