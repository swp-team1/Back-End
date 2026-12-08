package fpt.sportcentermanagement.modules.classmanagement.dto;

import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record ClassSessionRequest(
        @NotNull(message = "Sport class ID is required")
        Long sportClassId,

        @NotNull(message = "Coach ID is required")
        Long coachId,

        Long substituteCoachId,

        @NotNull(message = "Room ID is required")
        Long roomId,

        @NotNull(message = "Session date is required")
        LocalDate sessionDate,

        @NotNull(message = "Start time is required")
        LocalTime startTime,

        @NotNull(message = "End time is required")
        LocalTime endTime,

        @Min(value = 1, message = "Capacity must be at least 1")
        Integer capacity,

        ClassSessionStatus status
) {
}
