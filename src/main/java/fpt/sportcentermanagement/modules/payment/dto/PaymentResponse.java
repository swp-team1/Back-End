package fpt.sportcentermanagement.modules.payment.dto;

import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        Long id,
        Long subscriptionId,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus status,
        String checkoutUrl,
        Instant paidAt
) {
}
