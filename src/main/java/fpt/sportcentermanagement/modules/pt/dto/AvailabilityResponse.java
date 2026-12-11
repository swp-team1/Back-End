package fpt.sportcentermanagement.modules.pt.dto;

import fpt.sportcentermanagement.modules.pt.entity.CoachAvailability;

import java.time.LocalDate;
import java.time.LocalTime;

public record AvailabilityResponse(
        Long id,
        Long coachId,
        String coachName,
        LocalDate availableDate,
        LocalTime startTime,
        LocalTime endTime
) {
    public static AvailabilityResponse from(CoachAvailability availability) {
        return new AvailabilityResponse(
                availability.getId(),
                availability.getCoach().getId(),
                availability.getCoach().getFullName(),
                availability.getAvailableDate(),
                availability.getStartTime(),
                availability.getEndTime()
        );
    }
}
