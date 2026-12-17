package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.audit.repository.AuditLogRepository;
import fpt.sportcentermanagement.modules.invoice.dto.InvoiceResponse;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.payment.dto.CreateOnlineCheckoutRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.dto.SePayWebhookRequest;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentTransactionServiceTest {

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final AuditLogRepository auditLogRepository = mock(AuditLogRepository.class);
    private final MemberSubscriptionRepository subscriptionRepository = mock(MemberSubscriptionRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final SePayGateway sepayGateway = mock(SePayGateway.class);
    private final InvoiceService invoiceService = mock(InvoiceService.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final MemberSubscriptionService memberSubscriptionService = mock(MemberSubscriptionService.class);
    private final PaymentTransactionService transactionService = new PaymentTransactionService(
            paymentRepository,
            auditLogRepository,
            subscriptionRepository,
            userRepository,
            sepayGateway,
            invoiceService,
            notificationService,
            memberSubscriptionService
    );

    @Test
    void offlinePaymentActivatesSubscriptionAndIssuesInvoiceOnce() {
        User staff = user(4L);
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        when(paymentRepository.findByIdempotencyKey("cash-once")).thenReturn(Optional.empty());
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PENDING)).thenReturn(false);
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(userRepository.findByIdAndDeletedAtIsNull(4L)).thenReturn(Optional.of(staff));
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            payment.setId(42L);
            payment.setCreatedAt(Instant.now());
            payment.setUpdatedAt(Instant.now());
            return payment;
        });
        when(memberSubscriptionService.activateAfterSuccessfulPayment(eq(21L), any(Instant.class)))
                .thenAnswer(invocation -> {
                    subscription.setStatus(SubscriptionStatus.ACTIVE);
                    subscription.setRemainingSessions(5);
                    subscription.setActivatedAt(invocation.getArgument(1));
                    return SubscriptionStatus.ACTIVE;
                });
        when(invoiceService.issueForPaidPayment(any())).thenReturn(
                new InvoiceResponse(1L, 42L, 21L, "INV-000000000042", new BigDecimal("120000"), Instant.now())
        );

        var response = transactionService.recordOfflinePayment(
                4L,
                new RecordOfflinePaymentRequest(21L, PaymentMethod.CASH, "cash-once")
        );

        assertThat(response.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(response.provider()).isNull();
        assertThat(response.amount()).isEqualByComparingTo("120000.00");
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.getRemainingSessions()).isEqualTo(5);
        verify(invoiceService).issueForPaidPayment(any());
        verify(auditLogRepository).save(any());
        verify(notificationService).create(
                eq(8L),
                eq(NotificationType.PAYMENT_CONFIRMED),
                any(),
                any()
        );
    }

    @Test
    void rejectsOfflinePaymentWhenAnotherPendingAttemptExists() {
        MemberSubscription subscription = subscription(21L, user(8L));
        when(paymentRepository.findByIdempotencyKey("cash-second")).thenReturn(Optional.empty());
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PENDING)).thenReturn(true);
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));

        assertThatThrownBy(() -> transactionService.recordOfflinePayment(
                4L,
                new RecordOfflinePaymentRequest(21L, PaymentMethod.BANK_TRANSFER, "cash-second")
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("pending payment");

        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsOfflinePaymentWhileAnotherOnlinePaymentRequiresReconciliation() {
        MemberSubscription subscription = subscription(21L, user(8L));
        when(paymentRepository.findByIdempotencyKey("cash-reconciliation")).thenReturn(Optional.empty());
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PENDING)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.RECONCILIATION_REQUIRED))
                .thenReturn(true);
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));

        assertThatThrownBy(() -> transactionService.recordOfflinePayment(
                4L,
                new RecordOfflinePaymentRequest(21L, PaymentMethod.CASH, "cash-reconciliation")
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("requires gateway reconciliation");

        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsSepayCheckoutWhenPaidPaymentAlreadyExists() {
        MemberSubscription subscription = subscription(21L, user(8L));
        when(paymentRepository.findByIdempotencyKey("sepay-dup")).thenReturn(Optional.empty());
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(true);

        assertThatThrownBy(() -> transactionService.createOnlineCheckout(
                8L,
                new CreateOnlineCheckoutRequest(21L, "sepay-dup")
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("already has a paid payment");

        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void createOnlineCheckoutSetsSepayProviderQrUrlAndExpiresAt() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);

        when(paymentRepository.findByIdempotencyKey("sepay-new")).thenReturn(Optional.empty());
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PENDING)).thenReturn(false);
        when(sepayGateway.isConfigured()).thenReturn(true);
        when(userRepository.findByIdAndDeletedAtIsNull(8L)).thenReturn(Optional.of(member));
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment p = invocation.getArgument(0);
            p.setId(55L);
            return p;
        });
        when(sepayGateway.paymentCodeFor(55L)).thenReturn("DH55");
        when(sepayGateway.buildCheckoutQrUrl(55L, new BigDecimal("120000.00")))
                .thenReturn("https://qr.sepay.vn/img?acc=0123456789&bank=MBBank&amount=120000&des=DH55&template=compact");
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = transactionService.createOnlineCheckout(8L, new CreateOnlineCheckoutRequest(21L, "sepay-new"));

        assertThat(result.checkoutReady()).isTrue();
        assertThat(result.payment().provider()).isEqualTo(PaymentProvider.SEPAY);
        assertThat(result.payment().transactionReference()).isEqualTo("DH55");
        assertThat(result.payment().checkoutUrl()).contains("qr.sepay.vn/img").contains("des=DH55");
        assertThat(result.payment().expiresAt()).isNotNull();
    }

    @Test
    void verifiedSepayWebhookActivatesSubscriptionAndIsSafeToReplay() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        Payment payment = new Payment();
        payment.setId(42L);
        payment.setSubscription(subscription);
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.SEPAY);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setAmount(new BigDecimal("120000.00"));
        payment.setTransactionReference("DH42");

        SePayWebhookRequest webhook = new SePayWebhookRequest(
                9001L, "MBBank", "2026-12-16 15:00:00", "0123456789", "DH42",
                "Thanh toan DH42", "in", new BigDecimal("120000"), null, null, "FT2635000042", ""
        );
        when(sepayGateway.verifyWebhook("Apikey valid-key")).thenReturn(true);
        when(sepayGateway.extractPaymentId(webhook)).thenReturn(Optional.of(42L));
        when(sepayGateway.resolveBankReference(webhook)).thenReturn("FT2635000042");
        when(paymentRepository.findSubscriptionIdById(42L)).thenReturn(Optional.of(21L));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(payment));
        when(paymentRepository.existsByTransactionReferenceAndIdNot("FT2635000042", 42L)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(memberSubscriptionService.activateAfterSuccessfulPayment(eq(21L), any(Instant.class)))
                .thenAnswer(invocation -> {
                    subscription.setStatus(SubscriptionStatus.ACTIVE);
                    subscription.setRemainingSessions(5);
                    subscription.setActivatedAt(invocation.getArgument(1));
                    return SubscriptionStatus.ACTIVE;
                });
        when(invoiceService.issueForPaidPayment(any())).thenReturn(
                new InvoiceResponse(1L, 42L, 21L, "INV-000000000042", new BigDecimal("120000"), Instant.now())
        );

        transactionService.processSepayWebhook(webhook, "Apikey valid-key");
        transactionService.processSepayWebhook(webhook, "Apikey valid-key");
        transactionService.processSepayWebhook(webhook, "Apikey valid-key");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getTransactionReference()).isEqualTo("FT2635000042");
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        verify(invoiceService).issueForPaidPayment(payment);
        verify(notificationService).create(anyLong(), any(), any(), any());
    }

    @Test
    void lateSepayWebhookAfterCancellationMarksReconciliationAndNotifies() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        subscription.setStatus(SubscriptionStatus.ACTIVE);

        Payment cancelledPayment = new Payment();
        cancelledPayment.setId(42L);
        cancelledPayment.setSubscription(subscription);
        cancelledPayment.setMethod(PaymentMethod.ONLINE);
        cancelledPayment.setProvider(PaymentProvider.SEPAY);
        cancelledPayment.setStatus(PaymentStatus.FAILED);
        cancelledPayment.setCancelledAt(Instant.now().minusSeconds(60));
        cancelledPayment.setFailureReason("Cancelled");
        cancelledPayment.setAmount(new BigDecimal("120000.00"));
        cancelledPayment.setTransactionReference("DH42");

        SePayWebhookRequest webhook = new SePayWebhookRequest(
                9002L, "MBBank", "2026-12-16 15:20:00", "0123456789", "DH42",
                "Thanh toan DH42", "in", new BigDecimal("120000"), null, null, "FT2635000099", ""
        );
        when(sepayGateway.verifyWebhook("Apikey valid-key")).thenReturn(true);
        when(sepayGateway.extractPaymentId(webhook)).thenReturn(Optional.of(42L));
        when(sepayGateway.resolveBankReference(webhook)).thenReturn("FT2635000099");
        when(paymentRepository.findSubscriptionIdById(42L)).thenReturn(Optional.of(21L));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(cancelledPayment));
        when(paymentRepository.existsByTransactionReferenceAndIdNot("FT2635000099", 42L)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(true);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        transactionService.processSepayWebhook(webhook, "Apikey valid-key");
        transactionService.processSepayWebhook(webhook, "Apikey valid-key");

        assertThat(cancelledPayment.getStatus()).isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        assertThat(cancelledPayment.getPaidAt()).isNull();
        assertThat(cancelledPayment.getFailureReason()).contains("Cancelled").contains("Late SePay confirmation");
        assertThat(PaymentResponse.from(cancelledPayment).canPayOffline()).isFalse();
        assertThat(PaymentResponse.from(cancelledPayment).canRetryOnline()).isFalse();
        verify(memberSubscriptionService, never()).activateAfterSuccessfulPayment(anyLong(), any());
        verify(invoiceService, never()).issueForPaidPayment(any());
        verify(notificationService).create(
                eq(8L),
                eq(NotificationType.PAYMENT_FAILED),
                contains("Late"),
                contains("refund")
        );
        verify(notificationService).createForRole(
                eq(UserRole.MANAGER),
                eq(NotificationType.PAYMENT_RECONCILIATION_REQUIRED),
                any(),
                any()
        );
    }

    @Test
    void rejectsWebhookWhenAuthorizationIsInvalid() {
        SePayWebhookRequest webhook = new SePayWebhookRequest(
                9003L, "MBBank", null, "0123", "DH42", "DH42", "in",
                new BigDecimal("120000"), null, null, "REF", null
        );
        when(sepayGateway.verifyWebhook("Apikey wrong")).thenReturn(false);

        assertThatThrownBy(() -> transactionService.processSepayWebhook(webhook, "Apikey wrong"))
                .isInstanceOf(BusinessException.class)
                .satisfies(ex -> assertThat(((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        verify(paymentRepository, never()).findByIdForUpdate(anyLong());
    }

    @Test
    void ignoresOutgoingTransfersAndUnrelatedBankTransfers() {
        SePayWebhookRequest outgoing = new SePayWebhookRequest(
                9004L, "MBBank", null, "0123", "DH42", "DH42", "out",
                new BigDecimal("120000"), null, null, "REF", null
        );
        SePayWebhookRequest unrelated = new SePayWebhookRequest(
                9005L, "MBBank", null, "0123", null, "Chuyen tien an trua", "in",
                new BigDecimal("50000"), null, null, "REF2", null
        );
        when(sepayGateway.verifyWebhook(any())).thenReturn(true);
        when(sepayGateway.extractPaymentId(unrelated)).thenReturn(Optional.empty());

        transactionService.processSepayWebhook(outgoing, "Apikey ok");
        transactionService.processSepayWebhook(unrelated, "Apikey ok");

        verify(paymentRepository, never()).findByIdForUpdate(anyLong());
    }

    @Test
    void rejectsWebhookWhenTransferAmountDoesNotMatchOrder() {
        MemberSubscription subscription = subscription(21L, user(8L));
        Payment payment = new Payment();
        payment.setId(42L);
        payment.setSubscription(subscription);
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.SEPAY);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setAmount(new BigDecimal("120000.00"));

        SePayWebhookRequest wrongAmount = new SePayWebhookRequest(
                9006L, "MBBank", null, "0123", "DH42", "DH42", "in",
                new BigDecimal("50000"), null, null, "REF6", null
        );
        when(sepayGateway.verifyWebhook(any())).thenReturn(true);
        when(sepayGateway.extractPaymentId(wrongAmount)).thenReturn(Optional.of(42L));
        when(paymentRepository.findSubscriptionIdById(42L)).thenReturn(Optional.of(21L));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> transactionService.processSepayWebhook(wrongAmount, "Apikey ok"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("amount does not match");
    }

    @Test
    void sepayWebhookMarksReconciliationWhenAnotherPaymentOnSubscriptionNeedsReconciliation() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        Payment newPendingPayment = new Payment();
        newPendingPayment.setId(43L);
        newPendingPayment.setSubscription(subscription);
        newPendingPayment.setMethod(PaymentMethod.ONLINE);
        newPendingPayment.setProvider(PaymentProvider.SEPAY);
        newPendingPayment.setStatus(PaymentStatus.PENDING);
        newPendingPayment.setAmount(new BigDecimal("120000.00"));
        newPendingPayment.setExpiresAt(Instant.now().plusSeconds(600));
        newPendingPayment.setTransactionReference("DH43");

        SePayWebhookRequest webhook = new SePayWebhookRequest(
                9007L, "MBBank", "2026-12-17 14:00:00", "0123456789", "DH43",
                "Thanh toan DH43", "in", new BigDecimal("120000"), null, null, "FT2635000043", ""
        );
        when(sepayGateway.verifyWebhook("Apikey valid-key")).thenReturn(true);
        when(sepayGateway.extractPaymentId(webhook)).thenReturn(Optional.of(43L));
        when(sepayGateway.resolveBankReference(webhook)).thenReturn("FT2635000043");
        when(paymentRepository.findSubscriptionIdById(43L)).thenReturn(Optional.of(21L));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(43L)).thenReturn(Optional.of(newPendingPayment));
        when(paymentRepository.existsByTransactionReferenceAndIdNot("FT2635000043", 43L)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.RECONCILIATION_REQUIRED))
                .thenReturn(true);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        transactionService.processSepayWebhook(webhook, "Apikey valid-key");

        assertThat(newPendingPayment.getStatus()).isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        assertThat(newPendingPayment.getPaidAt()).isNull();
        assertThat(newPendingPayment.getFailureReason()).contains("requiring reconciliation");
        verify(memberSubscriptionService, never()).activateAfterSuccessfulPayment(anyLong(), any());
        verify(invoiceService, never()).issueForPaidPayment(any());
        verify(notificationService).createForRole(
                eq(UserRole.MANAGER),
                eq(NotificationType.PAYMENT_RECONCILIATION_REQUIRED),
                any(),
                any()
        );
    }

    @Test
    void sepayWebhookMarksReconciliationWhenPendingPaymentAlreadyExpired() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        Payment expiredPendingPayment = new Payment();
        expiredPendingPayment.setId(44L);
        expiredPendingPayment.setSubscription(subscription);
        expiredPendingPayment.setMethod(PaymentMethod.ONLINE);
        expiredPendingPayment.setProvider(PaymentProvider.SEPAY);
        expiredPendingPayment.setStatus(PaymentStatus.PENDING);
        expiredPendingPayment.setAmount(new BigDecimal("120000.00"));
        expiredPendingPayment.setExpiresAt(Instant.now().minusSeconds(30));
        expiredPendingPayment.setTransactionReference("DH44");

        SePayWebhookRequest webhook = new SePayWebhookRequest(
                9008L, "MBBank", "2026-12-17 14:20:00", "0123456789", "DH44",
                "Thanh toan DH44", "in", new BigDecimal("120000"), null, null, "FT2635000044", ""
        );
        when(sepayGateway.verifyWebhook("Apikey valid-key")).thenReturn(true);
        when(sepayGateway.extractPaymentId(webhook)).thenReturn(Optional.of(44L));
        when(sepayGateway.resolveBankReference(webhook)).thenReturn("FT2635000044");
        when(paymentRepository.findSubscriptionIdById(44L)).thenReturn(Optional.of(21L));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(44L)).thenReturn(Optional.of(expiredPendingPayment));
        when(paymentRepository.existsByTransactionReferenceAndIdNot("FT2635000044", 44L)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.RECONCILIATION_REQUIRED))
                .thenReturn(false);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        transactionService.processSepayWebhook(webhook, "Apikey valid-key");

        assertThat(expiredPendingPayment.getStatus()).isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        assertThat(expiredPendingPayment.getPaidAt()).isNull();
        assertThat(expiredPendingPayment.getFailureReason()).contains("Payment expired");
        verify(memberSubscriptionService, never()).activateAfterSuccessfulPayment(anyLong(), any());
        verify(invoiceService, never()).issueForPaidPayment(any());
        verify(notificationService).createForRole(
                eq(UserRole.MANAGER),
                eq(NotificationType.PAYMENT_RECONCILIATION_REQUIRED),
                any(),
                any()
        );
    }

    private User user(Long id) {
        User u = new User();
        u.setId(id);
        u.setFullName("User " + id);
        return u;
    }

    private MemberSubscription subscription(Long id, User member) {
        MemberSubscription subscription = new MemberSubscription();
        subscription.setId(id);
        subscription.setMember(member);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        subscription.setPriceAtPurchase(new BigDecimal("120000.00"));
        subscription.setDurationDaysAtPurchase(30);
        subscription.setSessionLimitAtPurchase(5);
        subscription.setStartDate(LocalDate.now());
        subscription.setEndDate(LocalDate.now().plusDays(30));
        return subscription;
    }
}
