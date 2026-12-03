package fpt.sportcentermanagement.modules.payment.dto;

import jakarta.validation.constraints.Size;

public record CancelPaymentRequest(
        @Size(max = 150) String reason
) {
}
