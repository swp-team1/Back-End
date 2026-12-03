package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.RecordPaymentRequest;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentTransactionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T08:00:00Z");

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private MemberSubscriptionRepository subscriptionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private InvoiceService invoiceService;

    @Mock
    private MemberSubscriptionService memberSubscriptionService;

    private PaymentTransactionService paymentTransactionService;
    private MemberSubscription subscription;
    private User receptionist;

    @BeforeEach
    void setUp() {
        paymentTransactionService = new PaymentTransactionService(
                paymentRepository,
                subscriptionRepository,
                userRepository,
                invoiceService,
                memberSubscriptionService,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        User member = new User();
        member.setId(7L);
        member.setRole(UserRole.MEMBER);
        member.setAccountStatus(AccountStatus.ACTIVE);

        receptionist = new User();
        receptionist.setId(8L);
        receptionist.setRole(UserRole.RECEPTIONIST);
        receptionist.setAccountStatus(AccountStatus.ACTIVE);

        subscription = new MemberSubscription();
        subscription.setId(15L);
        subscription.setMember(member);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        subscription.setPriceAtPurchase(new BigDecimal("125000.00"));
    }

    @Test
    void cashPaymentIssuesInvoiceAndActivatesPendingSubscription() {
        when(userRepository.findById(8L)).thenReturn(Optional.of(receptionist));
        when(paymentRepository.findByIdempotencyKey("cash-15")).thenReturn(Optional.empty());
        when(subscriptionRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.existsBySubscriptionIdAndStatus(15L, PaymentStatus.PAID)).thenReturn(false);
        when(paymentRepository.findBySubscriptionIdAndStatus(15L, PaymentStatus.PENDING))
                .thenReturn(List.of());
        org.mockito.Mockito.doAnswer(invocation -> {
            Payment payment = invocation.getArgument(0);
            payment.setId(41L);
            return null;
        }).when(paymentRepository).saveAndFlush(any(Payment.class));

        PaymentResponse response = paymentTransactionService.recordOfflinePayment(
                8L,
                new RecordPaymentRequest(15L, new BigDecimal("125000.00"), PaymentMethod.CASH, "cash-15")
        );

        assertEquals(41L, response.id());
        assertEquals(PaymentStatus.PAID, response.status());
        assertEquals(NOW, response.paidAt());
        verify(invoiceService).issueForPaidPayment(any(Payment.class));
        verify(memberSubscriptionService).activateAfterSuccessfulPayment(15L);
    }

    @Test
    void successfulPayOsWebhookIssuesInvoiceAndActivatesOnlyOnce() {
        Payment payment = new Payment();
        payment.setId(41L);
        payment.setSubscription(subscription);
        payment.setAmount(new BigDecimal("125000.00"));
        payment.setPaymentMethod(PaymentMethod.ONLINE);
        payment.setStatus(PaymentStatus.PENDING);
        when(paymentRepository.findByIdForUpdate(41L)).thenReturn(Optional.of(payment));

        paymentTransactionService.processPayOsWebhook(41L, 125000, "VND", "TX-123", true);
        paymentTransactionService.processPayOsWebhook(41L, 125000, "VND", "TX-123", true);

        assertEquals(PaymentStatus.PAID, payment.getStatus());
        assertEquals("TX-123", payment.getProviderTransactionId());
        assertEquals(NOW, payment.getPaidAt());
        verify(paymentRepository).saveAndFlush(payment);
        verify(invoiceService).issueForPaidPayment(payment);
        verify(memberSubscriptionService).activateAfterSuccessfulPayment(15L);
    }
}
