package fpt.sportcentermanagement.modules.classmanagement.dto;

import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record ClassScheduleRuleResponse(
        Long id,
        Long sportClassId,
        String sportClassName,
        DayOfWeek dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        LocalDate effectiveFrom,
        LocalDate effectiveUntil,
        Long coachId,
        String coachName,
        Long roomId,
        String roomName,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
    public static ClassScheduleRuleResponse from(ClassScheduleRule rule) {
        return new ClassScheduleRuleResponse(
                rule.getId(),
                rule.getSportClass().getId(),
                rule.getSportClass().getName(),
                rule.getDayOfWeek(),
                rule.getStartTime(),
                rule.getEndTime(),
                rule.getEffectiveFrom(),
                rule.getEffectiveUntil(),
                rule.getCoach() != null ? rule.getCoach().getId() : null,
                rule.getCoach() != null ? rule.getCoach().getFullName() : null,
                rule.getRoom() != null ? rule.getRoom().getId() : null,
                rule.getRoom() != null ? rule.getRoom().getName() : null,
                rule.getIsActive(),
                rule.getCreatedAt(),
                rule.getUpdatedAt()
        );
    }
}
