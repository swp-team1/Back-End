package fpt.sportcentermanagement.modules.payment.dto;

import jakarta.validation.constraints.Size;

public record CancelPaymentRequest(
        @Size(max = 500, message = "Cancellation reason must not exceed 500 characters")
        String reason
) {
}
