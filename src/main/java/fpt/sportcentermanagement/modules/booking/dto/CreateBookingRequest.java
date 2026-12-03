package fpt.sportcentermanagement.modules.booking.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateBookingRequest(
        @NotNull @Positive Long classSessionId,
        @NotNull @Positive Long subscriptionId
) {
}
