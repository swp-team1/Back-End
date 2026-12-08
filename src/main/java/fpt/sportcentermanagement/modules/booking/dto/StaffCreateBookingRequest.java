package fpt.sportcentermanagement.modules.booking.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record StaffCreateBookingRequest(
        @NotNull(message = "Member id is required")
        @Positive(message = "Member id must be positive")
        Long memberId,

        @NotNull(message = "Class session id is required")
        @Positive(message = "Class session id must be positive")
        Long classSessionId,

        @NotNull(message = "Subscription id is required")
        @Positive(message = "Subscription id must be positive")
        Long subscriptionId
) {
}
