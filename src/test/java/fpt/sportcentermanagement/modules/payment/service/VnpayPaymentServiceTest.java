package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.payment.vnpay.VnpayService;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VnpayPaymentServiceTest {

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final MemberSubscriptionRepository subscriptionRepository = mock(MemberSubscriptionRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final VnpayService vnpayService = mock(VnpayService.class);
    private final MemberSubscriptionService memberSubscriptionService = mock(MemberSubscriptionService.class);
    private final InvoiceService invoiceService = mock(InvoiceService.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final VnpayPaymentService paymentService = new VnpayPaymentService(
            paymentRepository,
            subscriptionRepository,
            userRepository,
            vnpayService,
            memberSubscriptionService,
            invoiceService,
            notificationService
    );

    @Test
    void code07RequiresReconciliationAndRepeatedIpnDoesNotDuplicateManagerNotification() {
        User member = new User();
        member.setId(8L);
        MemberSubscription subscription = new MemberSubscription();
        subscription.setId(21L);
        subscription.setMember(member);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        Payment payment = new Payment();
        payment.setId(42L);
        payment.setSubscription(subscription);
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.VNPAY);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setAmount(new BigDecimal("120000.00"));
        payment.setTransactionReference("VNP-42");
        Map<String, String> ipn = Map.of(
                "vnp_TxnRef", "VNP-42",
                "vnp_Amount", "12000000",
                "vnp_ResponseCode", "07",
                "vnp_TransactionStatus", "07"
        );
        when(vnpayService.verifySignature(ipn)).thenReturn(true);
        when(paymentRepository.findSubscriptionIdByTransactionReference("VNP-42")).thenReturn(Optional.of(21L));
        when(paymentRepository.findByTransactionReferenceForUpdate("VNP-42")).thenReturn(Optional.of(payment));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(subscription));

        assertThat(paymentService.processIpn(ipn).rspCode()).isEqualTo("00");
        assertThat(paymentService.processIpn(ipn).rspCode()).isEqualTo("00");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.RECONCILIATION_REQUIRED);
        assertThat(payment.getFailureReason()).contains("code 07");
        verify(notificationService, times(1)).createForRole(
                UserRole.MANAGER,
                NotificationType.PAYMENT_RECONCILIATION_REQUIRED,
                "VNPAY transaction requires reconciliation",
                "Payment 42 for subscription 21 returned code 07. Verify the transaction with VNPAY before refunding or accepting another payment."
        );
    }
}
