package fpt.sportcentermanagement.modules.payment.dto;

import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.modules.payment.entity.Payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;

public record PaymentResponse(
        Long id,
        Long subscriptionId,
        Long memberId,
        String memberName,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentProvider provider,
        PaymentStatus status,
        String transactionReference,
        String checkoutUrl,
        Instant paidAt,
        Instant createdAt,
        Instant expiresAt,
        Instant cancelledAt,
        String failureReason,
        boolean canRetryOnline,
        boolean canPayOffline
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
                resolveProvider(payment),
                payment.getStatus(),
                payment.getTransactionReference(),
                payment.getCheckoutUrl(),
                payment.getPaidAt(),
                payment.getCreatedAt(),
                payment.getExpiresAt(),
                payment.getCancelledAt(),
                payment.getFailureReason(),
                payment.getMethod() == PaymentMethod.ONLINE
                        && (payment.getStatus() == PaymentStatus.PENDING
                                || payment.getStatus() == PaymentStatus.FAILED)
                        && !requiresReconciliation(payment),
                payment.getStatus() == PaymentStatus.FAILED
                        && payment.getMethod() == PaymentMethod.ONLINE
                        && !requiresReconciliation(payment)
        );
    }

    private static boolean requiresReconciliation(Payment payment) {
        String failureReason = payment.getFailureReason();
        return payment.getStatus() == PaymentStatus.RECONCILIATION_REQUIRED
                || (failureReason != null && failureReason.toLowerCase(Locale.ROOT).contains("refund required"));
    }

    private static PaymentProvider resolveProvider(Payment payment) {
        if (payment.getProvider() != null) {
            return payment.getProvider();
        }
        if (payment.getMethod() != PaymentMethod.ONLINE) {
            return null;
        }
        String txRef = payment.getTransactionReference();
        String url = payment.getCheckoutUrl();
        if (txRef != null && txRef.toUpperCase(Locale.ROOT).startsWith("VNP")) {
            return PaymentProvider.VNPAY;
        }
        if (url != null && url.toLowerCase(Locale.ROOT).contains("vnp")) {
            return PaymentProvider.VNPAY;
        }
        if (url != null || txRef != null) {
            return PaymentProvider.PAYOS;
        }
        return null;
    }
}
