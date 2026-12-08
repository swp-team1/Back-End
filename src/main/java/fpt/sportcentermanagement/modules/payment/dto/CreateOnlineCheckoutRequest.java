package fpt.sportcentermanagement.modules.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateOnlineCheckoutRequest(
        @NotNull @Positive Long subscriptionId,
        @NotBlank @Size(max = 150) String idempotencyKey
) {
}
