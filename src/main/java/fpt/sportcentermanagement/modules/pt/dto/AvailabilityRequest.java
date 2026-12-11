package fpt.sportcentermanagement.modules.pt.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record AvailabilityRequest(
        Long coachId,
        @NotNull LocalDate availableDate,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime
) {
}
