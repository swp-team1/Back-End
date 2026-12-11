package fpt.sportcentermanagement.modules.pt.dto;

import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.common.enums.PtCreditStatus;
import fpt.sportcentermanagement.modules.pt.entity.PtBooking;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record PtBookingResponse(
        Long id,
        Long memberId,
        String memberName,
        Long coachId,
        String coachName,
        Long subscriptionId,
        LocalDate bookingDate,
        LocalTime startTime,
        LocalTime endTime,
        PtBookingStatus status,
        PtCreditStatus creditStatus,
        Instant bookedAt,
        Instant completedAt,
        Instant cancelledAt,
        String cancellationReason,
        String notes
) {
    public static PtBookingResponse from(PtBooking booking) {
        return new PtBookingResponse(
                booking.getId(),
                booking.getMember().getId(),
                booking.getMember().getFullName(),
                booking.getCoach().getId(),
                booking.getCoach().getFullName(),
                booking.getSubscription().getId(),
                booking.getBookingDate(),
                booking.getStartTime(),
                booking.getEndTime(),
                booking.getStatus(),
                booking.getCreditStatus(),
                booking.getBookedAt(),
                booking.getCompletedAt(),
                booking.getCancelledAt(),
                booking.getCancellationReason(),
                booking.getNotes()
        );
    }
}
