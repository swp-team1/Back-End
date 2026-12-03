package fpt.sportcentermanagement.modules.classmanagement.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

public record ClassScheduleRuleRequest(
        @NotNull @Positive Long sportClassId,
        @NotNull DayOfWeek dayOfWeek,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotNull LocalDate effectiveFrom,
        LocalDate effectiveUntil,
        @NotNull @Positive Long coachId,
        @NotNull @Positive Long roomId
) {
}
