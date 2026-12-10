package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.invoice.dto.InvoiceResponse;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import fpt.sportcentermanagement.modules.audit.repository.AuditLogRepository;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.payment.dto.CreateOnlineCheckoutRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.PayosWebhookRequest;
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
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
    private final PayosGateway payosGateway = mock(PayosGateway.class);
    private final InvoiceService invoiceService = mock(InvoiceService.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final MemberSubscriptionService memberSubscriptionService = mock(MemberSubscriptionService.class);
    private final PaymentTransactionService transactionService = new PaymentTransactionService(
            paymentRepository,
            auditLogRepository,
            subscriptionRepository,
            userRepository,
            payosGateway,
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
        assertThat(subscription.getActivatedAt()).isNotNull();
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
        when(paymentRepository.existsBySubscriptionIdAndStatus(
                21L,
                PaymentStatus.RECONCILIATION_REQUIRED
        )).thenReturn(true);
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));

        assertThatThrownBy(() -> transactionService.recordOfflinePayment(
                4L,
                new RecordOfflinePaymentRequest(21L, PaymentMethod.CASH, "cash-reconciliation")
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("requires gateway reconciliation");

        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsPayosCheckoutWhenPaidPaymentAlreadyExists() {
        MemberSubscription subscription = subscription(21L, user(8L));
        when(paymentRepository.findByIdempotencyKey("payos-dup")).thenReturn(Optional.empty());
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(true);

        assertThatThrownBy(() -> transactionService.createOnlineCheckout(
                8L,
                new CreateOnlineCheckoutRequest(21L, "payos-dup")
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("already has a paid payment");

        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void createOnlineCheckoutSetsPayosProviderAndPassesExpiresAt() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        var pkg = new fpt.sportcentermanagement.modules.membership.entity.MembershipPackage();
        pkg.setName("Monthly membership");
        subscription.setMembershipPackage(pkg);

        when(paymentRepository.findByIdempotencyKey("payos-new")).thenReturn(Optional.empty());
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PENDING)).thenReturn(false);
        when(userRepository.findByIdAndDeletedAtIsNull(8L)).thenReturn(Optional.of(member));
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment p = invocation.getArgument(0);
            p.setId(55L);
            return p;
        });
        when(payosGateway.findCheckout(55L, new BigDecimal("120000.00"))).thenReturn(Optional.empty());
        when(payosGateway.createCheckout(eq(55L), eq(new BigDecimal("120000.00")), eq("Monthly membership"), any(Instant.class)))
                .thenReturn(new PayosGateway.CheckoutLink("link-55", "https://pay.payos.vn/web/link-55"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = transactionService.createOnlineCheckout(8L, new CreateOnlineCheckoutRequest(21L, "payos-new"));

        assertThat(result.checkoutReady()).isTrue();
        assertThat(result.payment().provider()).isEqualTo(PaymentProvider.PAYOS);
        assertThat(result.payment().expiresAt()).isNotNull();
        verify(payosGateway).createCheckout(eq(55L), eq(new BigDecimal("120000.00")), eq("Monthly membership"), any(Instant.class));
    }

    @Test
    void verifiedPayosWebhookActivatesSubscriptionAndIsSafeToReplay() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        Payment payment = new Payment();
        payment.setId(42L);
        payment.setSubscription(subscription);
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.PAYOS);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setAmount(new BigDecimal("120000.00"));
        payment.setTransactionReference("payos-link-42");
        PayosWebhookRequest webhook = new PayosWebhookRequest(
                "00",
                "success",
                true,
                Map.of(
                        "orderCode", 42,
                        "amount", 120000,
                        "currency", "VND",
                        "paymentLinkId", "payos-link-42",
                        "code", "00",
                        "reference", "bank-42"
                ),
                "signed"
        );
        when(payosGateway.verifyWebhook(webhook.data(), webhook.signature())).thenReturn(true);
        when(paymentRepository.findSubscriptionIdById(42L)).thenReturn(Optional.of(21L));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(payment));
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

        transactionService.processPayosWebhook(webhook);
        transactionService.processPayosWebhook(webhook);
        transactionService.processPayosWebhook(webhook);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getTransactionReference()).isEqualTo("bank-42");
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        verify(invoiceService).issueForPaidPayment(payment);
        verify(notificationService).create(anyLong(), any(), any(), any());
    }

    @Test
    void latePayosWebhookAfterCancellationOrDuplicatePaymentIsIgnoredSafely() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        subscription.setStatus(SubscriptionStatus.ACTIVE);

        Payment cancelledPayment = new Payment();
        cancelledPayment.setId(42L);
        cancelledPayment.setSubscription(subscription);
        cancelledPayment.setMethod(PaymentMethod.ONLINE);
        cancelledPayment.setProvider(PaymentProvider.PAYOS);
        cancelledPayment.setStatus(PaymentStatus.FAILED);
        cancelledPayment.setCancelledAt(Instant.now().minusSeconds(60));
        cancelledPayment.setFailureReason("Cancelled");
        cancelledPayment.setAmount(new BigDecimal("120000.00"));
        cancelledPayment.setTransactionReference("payos-link-42");

        PayosWebhookRequest webhook = new PayosWebhookRequest(
                "00",
                "success",
                true,
                Map.of(
                        "orderCode", 42,
                        "amount", 120000,
                        "currency", "VND",
                        "paymentLinkId", "payos-link-42",
                        "code", "00",
                        "reference", "bank-late-42"
                ),
                "signed"
        );
        when(payosGateway.verifyWebhook(webhook.data(), webhook.signature())).thenReturn(true);
        when(paymentRepository.findSubscriptionIdById(42L)).thenReturn(Optional.of(21L));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(cancelledPayment));
        when(paymentRepository.existsBySubscriptionIdAndStatus(21L, PaymentStatus.PAID)).thenReturn(true);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        transactionService.processPayosWebhook(webhook);
        transactionService.processPayosWebhook(webhook);

        assertThat(cancelledPayment.getStatus()).isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        assertThat(cancelledPayment.getPaidAt()).isNull();
        assertThat(cancelledPayment.getFailureReason()).contains("Cancelled").contains("Late PayOS confirmation");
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
                eq(fpt.sportcentermanagement.common.enums.UserRole.MANAGER),
                eq(NotificationType.PAYMENT_RECONCILIATION_REQUIRED),
                any(),
                any()
        );
    }

    @Test
    void rejectsWebhookWhenSignatureIsInvalid() {
        PayosWebhookRequest webhook = new PayosWebhookRequest(
                "00",
                "success",
                true,
                Map.of("orderCode", 42, "amount", 120000, "code", "00"),
                "bad-signature"
        );
        when(payosGateway.verifyWebhook(webhook.data(), webhook.signature())).thenReturn(false);

        assertThatThrownBy(() -> transactionService.processPayosWebhook(webhook))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("signature");

        verify(paymentRepository, never()).findByIdForUpdate(anyLong());
    }

    @Test
    void unsuccessfulPayosWebhookDoesNotFailPaymentUntilGatewayConfirmsClosedLink() {
        MemberSubscription subscription = subscription(21L, user(8L));
        Payment payment = new Payment();
        payment.setId(42L);
        payment.setSubscription(subscription);
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.PAYOS);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setAmount(new BigDecimal("120000.00"));
        PayosWebhookRequest webhook = new PayosWebhookRequest(
                "01",
                "failed",
                false,
                Map.of("orderCode", 42, "amount", 120000, "code", "01"),
                "signed"
        );
        when(payosGateway.verifyWebhook(webhook.data(), webhook.signature())).thenReturn(true);
        when(paymentRepository.findSubscriptionIdById(42L)).thenReturn(Optional.of(21L));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(payment));
        when(payosGateway.isCheckoutClosed(42L, new BigDecimal("120000.00"), null)).thenReturn(false);

        transactionService.processPayosWebhook(webhook);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        verify(notificationService, never()).create(anyLong(), any(), any(), any());
    }

    @Test
    void retryWithSameKeyRecoversAnExistingPayosLinkWithoutCreatingAnother() {
        User member = user(8L);
        MemberSubscription subscription = subscription(21L, member);
        fpt.sportcentermanagement.modules.membership.entity.MembershipPackage membershipPackage =
                new fpt.sportcentermanagement.modules.membership.entity.MembershipPackage();
        membershipPackage.setName("Monthly membership");
        subscription.setMembershipPackage(membershipPackage);
        Payment payment = new Payment();
        payment.setId(42L);
        payment.setSubscription(subscription);
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.PAYOS);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setAmount(new BigDecimal("120000.00"));
        payment.setIdempotencyKey("online-once");
        when(paymentRepository.findByIdempotencyKey("online-once")).thenReturn(Optional.of(payment));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(payment));
        when(payosGateway.findCheckout(42L, new BigDecimal("120000.00")))
                .thenReturn(Optional.of(new PayosGateway.CheckoutLink(
                        "link-42",
                        "https://pay.payos.vn/web/link-42"
                )));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = transactionService.createOnlineCheckout(
                8L,
                new CreateOnlineCheckoutRequest(21L, "online-once")
        );

        assertThat(result.checkoutReady()).isTrue();
        assertThat(result.payment().provider()).isEqualTo(PaymentProvider.PAYOS);
        assertThat(result.payment().checkoutUrl()).isEqualTo("https://pay.payos.vn/web/link-42");
        verify(payosGateway, never()).createCheckout(anyLong(), any(), any());
        verify(payosGateway, never()).createCheckout(anyLong(), any(), any(), any());
    }

    private MemberSubscription subscription(Long id, User member) {
        MemberSubscription subscription = new MemberSubscription();
        subscription.setId(id);
        subscription.setMember(member);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        subscription.setStartDate(LocalDate.now());
        subscription.setEndDate(LocalDate.now().plusDays(29));
        subscription.setDurationDaysAtPurchase(30);
        subscription.setSessionLimitAtPurchase(5);
        subscription.setPriceAtPurchase(new BigDecimal("120000.00"));
        return subscription;
    }

    private User user(Long id) {
        User user = new User();
        user.setId(id);
        user.setFullName("Test user");
        return user;
    }
}
