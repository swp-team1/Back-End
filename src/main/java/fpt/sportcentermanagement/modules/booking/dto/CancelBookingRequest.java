package fpt.sportcentermanagement.modules.booking.dto;

import jakarta.validation.constraints.Size;

public record CancelBookingRequest(
        @Size(max = 500, message = "Cancellation reason must not exceed 500 characters")
        String cancellationReason
) {
}
