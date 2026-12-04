package fpt.sportcentermanagement.modules.booking.dto;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record BookingResponse(
        Long id,
        Long classSessionId,
        String className,
        LocalDate sessionDate,
        LocalTime startTime,
        LocalTime endTime,
        Long subscriptionId,
        BookingStatus status,
        Instant bookedAt
) {
    public static BookingResponse from(ClassBooking booking) {
        var session = booking.getClassSession();
        return new BookingResponse(
                booking.getId(),
                session.getId(),
                session.getSportClass().getName(),
                session.getSessionDate(),
                session.getStartTime(),
                session.getEndTime(),
                booking.getSubscription().getId(),
                booking.getStatus(),
                booking.getBookedAt()
        );
    }
}
