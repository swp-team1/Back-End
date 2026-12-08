package fpt.sportcentermanagement.modules.payment.dto;

import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.modules.payment.entity.Payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        Long id,
        Long subscriptionId,
        Long memberId,
        String memberName,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus status,
        String transactionReference,
        String checkoutUrl,
        Instant paidAt,
        Instant createdAt,
        Instant expiresAt,
        Instant cancelledAt,
        String failureReason
) {
    public static PaymentResponse from(Payment payment) {
        var member = payment.getSubscription() != null ? payment.getSubscription().getMember() : null;
        return new PaymentResponse(
                payment.getId(),
                payment.getSubscription().getId(),
                member != null ? member.getId() : null,
                member != null ? member.getFullName() : null,
                payment.getAmount(),
                payment.getMethod(),
                payment.getStatus(),
                payment.getTransactionReference(),
                payment.getCheckoutUrl(),
                payment.getPaidAt(),
                payment.getCreatedAt(),
                payment.getExpiresAt(),
                payment.getCancelledAt(),
                payment.getFailureReason()
        );
    }
}
