package fpt.sportcentermanagement.modules.classmanagement.dto;

import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record ClassSessionResponse(
        Long id,
        Long sportClassId,
        String sportClassName,
        Long disciplineId,
        String disciplineName,
        Long scheduleRuleId,
        Long coachId,
        String coachName,
        Long substituteCoachId,
        String substituteCoachName,
        Long roomId,
        String roomName,
        LocalDate sessionDate,
        LocalTime startTime,
        LocalTime endTime,
        Integer capacity,
        Integer currentBookings,
        Integer availableSpots,
        ClassSessionStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static ClassSessionResponse from(ClassSession session) {
        int available = Math.max(0, session.getCapacity() - session.getCurrentBookings());
        return new ClassSessionResponse(
                session.getId(),
                session.getSportClass().getId(),
                session.getSportClass().getName(),
                session.getSportClass().getDiscipline().getId(),
                session.getSportClass().getDiscipline().getName(),
                session.getScheduleRule() != null ? session.getScheduleRule().getId() : null,
                session.getCoach().getId(),
                session.getCoach().getFullName(),
                session.getSubstituteCoach() != null ? session.getSubstituteCoach().getId() : null,
                session.getSubstituteCoach() != null ? session.getSubstituteCoach().getFullName() : null,
                session.getRoom().getId(),
                session.getRoom().getName(),
                session.getSessionDate(),
                session.getStartTime(),
                session.getEndTime(),
                session.getCapacity(),
                session.getCurrentBookings(),
                available,
                session.getStatus(),
                session.getCreatedAt(),
                session.getUpdatedAt()
        );
    }
}
