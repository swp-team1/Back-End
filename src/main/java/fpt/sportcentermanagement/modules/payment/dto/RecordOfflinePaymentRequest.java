package fpt.sportcentermanagement.modules.payment.dto;

import fpt.sportcentermanagement.common.enums.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RecordOfflinePaymentRequest(
        @NotNull @Positive Long subscriptionId,
        @NotNull PaymentMethod paymentMethod,
        @NotBlank @Size(max = 150) String idempotencyKey
) {
}
