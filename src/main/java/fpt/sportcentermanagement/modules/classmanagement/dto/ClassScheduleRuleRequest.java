package fpt.sportcentermanagement.modules.classmanagement.dto;

import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

public record ClassScheduleRuleRequest(
        @NotNull(message = "Sport class ID is required")
        Long sportClassId,

        @NotNull(message = "Day of week is required")
        DayOfWeek dayOfWeek,

        @NotNull(message = "Start time is required")
        LocalTime startTime,

        @NotNull(message = "End time is required")
        LocalTime endTime,

        @NotNull(message = "Effective from date is required")
        LocalDate effectiveFrom,

        LocalDate effectiveUntil,

        @NotNull(message = "Coach ID is required")
        Long coachId,

        @NotNull(message = "Room ID is required")
        Long roomId,

        Boolean isActive
) {
}
