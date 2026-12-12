package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final MemberSubscriptionRepository subscriptionRepository = mock(MemberSubscriptionRepository.class);
    private final PaymentTransactionService transactionService = mock(PaymentTransactionService.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final PaymentExportService paymentExportService = mock(PaymentExportService.class);
    private final PayosGateway payosGateway = mock(PayosGateway.class);

    private final PaymentService paymentService = new PaymentService(
            paymentRepository,
            subscriptionRepository,
            transactionService,
            notificationService,
            paymentExportService,
            payosGateway,
            15
    );

    @Test
    void cancelPendingPayosPaymentSyncsWithGatewayAndMarksPaidGatewayForReconciliation() {
        User member = user(10L);
        MemberSubscription subscription = subscription(20L, member);

        Payment payosPending = payment(101L, subscription, PaymentMethod.ONLINE, PaymentProvider.PAYOS, "payos-link-101");
        when(paymentRepository.findSubscriptionIdById(101L)).thenReturn(Optional.of(20L));
        when(subscriptionRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(payosPending));
        when(payosGateway.cancelPayment(101L, "Changed mind")).thenReturn(PayosGateway.CancelOutcome.CANCELLED);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        var cancelled = paymentService.cancelPendingPayment(10L, UserRole.MEMBER, 101L, "Changed mind");
        assertThat(cancelled.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(cancelled.provider()).isEqualTo(PaymentProvider.PAYOS);
        verify(payosGateway).cancelPayment(101L, "Changed mind");

        Payment alreadyPaidAtGateway = payment(102L, subscription, PaymentMethod.ONLINE, PaymentProvider.PAYOS, "payos-link-102");
        when(paymentRepository.findSubscriptionIdById(102L)).thenReturn(Optional.of(20L));
        when(paymentRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(alreadyPaidAtGateway));
        when(payosGateway.cancelPayment(102L, "Cancelled")).thenReturn(PayosGateway.CancelOutcome.ALREADY_PAID);

        var unresolved = paymentService.cancelPendingPayment(10L, UserRole.MEMBER, 102L, null);
        assertThat(unresolved.status()).isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        assertThat(unresolved.canPayOffline()).isFalse();
        verify(notificationService).createForRole(
                eq(UserRole.MANAGER),
                eq(NotificationType.PAYMENT_RECONCILIATION_REQUIRED),
                any(),
                any()
        );
    }

    @Test
    void expirePendingPaymentsSkipsUnknownOnlineGateway() {
        User member = user(10L);
        MemberSubscription subscription = subscription(20L, member);
        Payment expiredPayos = payment(201L, subscription, PaymentMethod.ONLINE, PaymentProvider.PAYOS, "payos-link-201");
        Payment expiredUnknown = payment(202L, subscription, PaymentMethod.ONLINE, null, "legacy-link-202");
        expiredUnknown.setCheckoutUrl("https://gateway.example/checkout");

        when(paymentRepository.findExpiredPendingIds(eq(PaymentStatus.PENDING), any(), any()))
                .thenReturn(List.of(201L, 202L));
        when(paymentRepository.findSubscriptionIdById(201L)).thenReturn(Optional.of(20L));
        when(paymentRepository.findSubscriptionIdById(202L)).thenReturn(Optional.of(20L));
        when(subscriptionRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(201L)).thenReturn(Optional.of(expiredPayos));
        when(paymentRepository.findByIdForUpdate(202L)).thenReturn(Optional.of(expiredUnknown));
        when(payosGateway.cancelPayment(201L, "Payment expired")).thenReturn(PayosGateway.CancelOutcome.CANCELLED);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        int expired = paymentService.expirePendingPayments();

        assertThat(expired).isEqualTo(2);
        verify(payosGateway).cancelPayment(201L, "Payment expired");
        verify(payosGateway, never()).cancelPayment(eq(202L), any());
        assertThat(expiredUnknown.getStatus()).isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        verify(notificationService).createForRole(
                eq(UserRole.MANAGER),
                eq(NotificationType.PAYMENT_RECONCILIATION_REQUIRED),
                any(),
                any()
        );
        verify(notificationService).create(
                eq(10L),
                eq(NotificationType.PAYMENT_FAILED),
                eq("Payment expired"),
                any()
        );
    }

    @Test
    void expiryLeavesPayosPaymentPendingWhenGatewayClosureCannotBeConfirmed() {
        MemberSubscription subscription = subscription(20L, user(10L));
        Payment payment = payment(203L, subscription, PaymentMethod.ONLINE, PaymentProvider.PAYOS, null);
        when(paymentRepository.findExpiredPendingIds(eq(PaymentStatus.PENDING), any(), any()))
                .thenReturn(List.of(203L));
        when(paymentRepository.findSubscriptionIdById(203L)).thenReturn(Optional.of(20L));
        when(subscriptionRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(203L)).thenReturn(Optional.of(payment));
        when(payosGateway.cancelPayment(203L, "Payment expired"))
                .thenThrow(new BusinessException(org.springframework.http.HttpStatus.BAD_GATEWAY, "PayOS unavailable"));

        assertThat(paymentService.expirePendingPayments()).isZero();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(notificationService, never()).create(any(), any(), any(), any());
    }

    @Test
    void unknownOnlinePaymentCannotBeCancelledWithoutGatewayConfirmation() {
        MemberSubscription subscription = subscription(20L, user(10L));
        Payment payment = payment(204L, subscription, PaymentMethod.ONLINE, null, "legacy-link-204");
        payment.setCheckoutUrl("https://gateway.example/checkout");
        when(paymentRepository.findSubscriptionIdById(204L)).thenReturn(Optional.of(20L));
        when(subscriptionRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(204L)).thenReturn(Optional.of(payment));

        var unresolved = paymentService.cancelPendingPayment(10L, UserRole.MEMBER, 204L, null);
        assertThat(unresolved.status()).isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        assertThat(unresolved.canPayOffline()).isFalse();
        verify(payosGateway, never()).cancelPayment(eq(204L), any());
    }

    @Test
    void concurrentOfflineRequestReplaysThePaymentCreatedByTheFirstRequest() {
        MemberSubscription subscription = subscription(20L, user(10L));
        Payment existing = payment(205L, subscription, PaymentMethod.CASH, null, null);
        existing.setStatus(PaymentStatus.PAID);
        when(paymentRepository.findByIdempotencyKey("offline-key"))
                .thenReturn(Optional.empty(), Optional.of(existing));
        when(transactionService.recordOfflinePayment(eq(99L), any()))
                .thenThrow(new DataIntegrityViolationException("duplicate idempotency key"));

        var response = paymentService.recordOfflinePayment(
                99L,
                new fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest(
                        20L,
                        PaymentMethod.CASH,
                        "offline-key"
                )
        );

        assertThat(response.id()).isEqualTo(205L);
        assertThat(response.status()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void excelExportRejectsMoreThanConfiguredMaximumRows() {
        when(paymentRepository.findAll(
                org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<Payment>>any(),
                any(Pageable.class)
        ))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 10_001), 10_001));

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> paymentService.exportPaymentsExcel(null, null, null, null, null)
        ).isInstanceOf(BusinessException.class)
                .hasMessageContaining("limited to 10000");
        verify(paymentExportService, never()).exportPaymentsExcel(any());
    }

    private User user(Long id) {
        User u = new User();
        u.setId(id);
        u.setFullName("Member");
        return u;
    }

    private MemberSubscription subscription(Long id, User member) {
        MemberSubscription s = new MemberSubscription();
        s.setId(id);
        s.setMember(member);
        return s;
    }

    private Payment payment(Long id, MemberSubscription sub, PaymentMethod method, PaymentProvider provider, String txRef) {
        Payment p = new Payment();
        p.setId(id);
        p.setSubscription(sub);
        p.setAmount(new BigDecimal("120000.00"));
        p.setMethod(method);
        p.setProvider(provider);
        p.setStatus(PaymentStatus.PENDING);
        p.setTransactionReference(txRef);
        p.setExpiresAt(Instant.now().minusSeconds(60));
        return p;
    }
}
