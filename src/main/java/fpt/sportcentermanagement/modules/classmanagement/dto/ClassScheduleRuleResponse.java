package fpt.sportcentermanagement.modules.classmanagement.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

public record ClassScheduleRuleResponse(
        Long id,
        Long sportClassId,
        DayOfWeek dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        LocalDate effectiveFrom,
        LocalDate effectiveUntil,
        Long coachId,
        Long roomId,
        Boolean isActive
) {
}
