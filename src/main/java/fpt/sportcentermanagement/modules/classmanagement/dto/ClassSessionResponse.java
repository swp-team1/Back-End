package fpt.sportcentermanagement.modules.classmanagement.dto;

import fpt.sportcentermanagement.common.enums.ClassSessionStatus;

import java.time.LocalDate;
import java.time.LocalTime;

public record ClassSessionResponse(
        Long id,
        Long sportClassId,
        Long coachId,
        Long roomId,
        LocalDate sessionDate,
        LocalTime startTime,
        LocalTime endTime,
        Integer currentBookings,
        ClassSessionStatus status
) {
}
