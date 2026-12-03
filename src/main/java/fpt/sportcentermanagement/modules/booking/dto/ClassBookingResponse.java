package fpt.sportcentermanagement.modules.booking.dto;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.BookingCreditStatus;

import java.time.Instant;

public record ClassBookingResponse(
        Long id,
        Long classSessionId,
        Long memberId,
        Long subscriptionId,
        BookingStatus status,
        BookingCreditStatus creditStatus,
        Instant bookedAt,
        Instant cancelledAt,
        String cancellationReason
) {
}
