package fpt.sportcentermanagement.modules.classmanagement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;
import java.time.LocalTime;

public record ClassSessionRequest(
        @NotNull @Positive Long sportClassId,
        @NotNull @Positive Long coachId,
        @NotNull @Positive Long roomId,
        @NotNull LocalDate sessionDate,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime
) {
}
