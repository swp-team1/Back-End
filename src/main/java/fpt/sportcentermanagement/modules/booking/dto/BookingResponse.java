package fpt.sportcentermanagement.modules.booking.dto;

import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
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
        Long memberId,
        String memberName,
        Long subscriptionId,
        BookingStatus status,
        BookingCreditStatus creditStatus,
        Instant bookedAt,
        Instant cancelledAt,
        String cancellationReason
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
                booking.getMember().getId(),
                booking.getMember().getFullName(),
                booking.getSubscription().getId(),
                booking.getStatus(),
                booking.getCreditStatus(),
                booking.getBookedAt(),
                booking.getCancelledAt(),
                booking.getCancellationReason()
        );
    }
}
