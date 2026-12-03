package fpt.sportcentermanagement.modules.booking.dto;

import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;

import java.time.Instant;

public record BookingRosterResponse(
        Long bookingId,
        Long memberId,
        String memberName,
        String memberEmail,
        String memberPhone,
        BookingStatus status,
        BookingCreditStatus creditStatus,
        Instant bookedAt
) {
}
