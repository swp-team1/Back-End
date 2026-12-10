package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.payment.dto.CreateOnlineCheckoutRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.VnpayIpnResponse;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.payment.vnpay.VnpayService;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Handles idempotent VNPAY Sandbox checkout creation and HMAC-SHA512 IPN/Return callbacks.
 */
@Service
public class VnpayPaymentService {

    private static final Logger log = LoggerFactory.getLogger(VnpayPaymentService.class);

    private final PaymentRepository paymentRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final VnpayService vnpayService;
    private final MemberSubscriptionService memberSubscriptionService;
    private final InvoiceService invoiceService;
    private final NotificationService notificationService;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate readTx;

    public VnpayPaymentService(
            PaymentRepository paymentRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            VnpayService vnpayService,
            MemberSubscriptionService memberSubscriptionService,
            InvoiceService invoiceService,
            NotificationService notificationService) {
        this(
                paymentRepository,
                subscriptionRepository,
                userRepository,
                vnpayService,
                memberSubscriptionService,
                invoiceService,
                notificationService,
                null
        );
    }

    @Autowired
    public VnpayPaymentService(
            PaymentRepository paymentRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            VnpayService vnpayService,
            MemberSubscriptionService memberSubscriptionService,
            InvoiceService invoiceService,
            NotificationService notificationService,
            PlatformTransactionManager transactionManager) {
        this.paymentRepository = paymentRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.vnpayService = vnpayService;
        this.memberSubscriptionService = memberSubscriptionService;
        this.invoiceService = invoiceService;
        this.notificationService = notificationService;
        if (transactionManager != null) {
            this.writeTx = new TransactionTemplate(transactionManager);
            this.readTx = new TransactionTemplate(transactionManager);
            this.readTx.setReadOnly(true);
        } else {
            this.writeTx = null;
            this.readTx = null;
        }
    }

    public PaymentResponse createCheckout(Long memberId, CreateOnlineCheckoutRequest request, String clientIp) {
        try {
            return runInTx(writeTx, () -> doCreateCheckout(memberId, request, clientIp));
        } catch (DataIntegrityViolationException ex) {
            return runInTx(readTx, () -> {
                Payment concurrent = paymentRepository.findByIdempotencyKey(request.idempotencyKey())
                        .orElseThrow(() -> ex);
                validateReplay(concurrent, memberId, request.subscriptionId());
                return PaymentResponse.from(concurrent);
            });
        }
    }

    private PaymentResponse doCreateCheckout(Long memberId, CreateOnlineCheckoutRequest request, String clientIp) {
        Payment existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            validateReplay(existing, memberId, request.subscriptionId());
            return PaymentResponse.from(existing);
        }

        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(request.subscriptionId())
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", request.subscriptionId()));
        if (!Objects.equals(subscription.getMember().getId(), memberId)) {
            throw new ResourceNotFoundException("Subscription", request.subscriptionId());
        }
        existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            validateReplay(existing, memberId, request.subscriptionId());
            return PaymentResponse.from(existing);
        }
        if (subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not awaiting payment");
        }
        if (paymentRepository.existsBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PAID)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription already has a paid payment");
        }
        if (paymentRepository.existsBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PENDING)) {
            throw new BusinessException(HttpStatus.CONFLICT, "A pending payment already exists for this subscription");
        }
        if (paymentRepository.existsBySubscriptionIdAndStatus(
                subscription.getId(),
                PaymentStatus.RECONCILIATION_REQUIRED
        )) {
            throw new BusinessException(HttpStatus.CONFLICT, "A payment requires gateway reconciliation");
        }

        var member = userRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("User", memberId));

        Payment payment = new Payment();
        payment.setSubscription(subscription);
        payment.setAmount(subscription.getPriceAtPurchase());
        payment.setMethod(PaymentMethod.ONLINE);
        payment.setProvider(PaymentProvider.VNPAY);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setIdempotencyKey(request.idempotencyKey());
        payment.setCreatedBy(member);
        payment.setTransactionReference(generateTxnRef());
        payment.setExpiresAt(Instant.now().plus(Duration.ofMinutes(Math.max(1L, vnpayService.expireMinutes()))));

        String checkoutUrl = vnpayService.buildPaymentUrl(
                payment,
                "Thanh toan goi tap #" + subscription.getId(),
                clientIp
        );
        payment.setCheckoutUrl(checkoutUrl);
        payment = paymentRepository.saveAndFlush(payment);

        log.info("Created VNPAY checkout paymentId={} txRef={}", payment.getId(), payment.getTransactionReference());
        return PaymentResponse.from(payment);
    }

    @Transactional
    public VnpayIpnResponse processIpn(Map<String, String> params) {
        if (!vnpayService.verifySignature(params)) {
            log.warn("Rejected VNPAY IPN due to invalid checksum");
            return new VnpayIpnResponse("97", "Invalid Checksum");
        }

        String txnRef = params.get("vnp_TxnRef");
        if (txnRef == null || txnRef.isBlank()) {
            return new VnpayIpnResponse("01", "Order not Found");
        }

        // Canonical lock order: MemberSubscription -> Payment
        paymentRepository.findSubscriptionIdByTransactionReference(txnRef)
                .ifPresent(subscriptionRepository::findByIdForUpdate);

        Payment payment = paymentRepository.findByTransactionReferenceForUpdate(txnRef).orElse(null);
        if (payment == null) {
            return new VnpayIpnResponse("01", "Order not Found");
        }
        if (payment.getMethod() != PaymentMethod.ONLINE
                || (payment.getProvider() != null && payment.getProvider() != PaymentProvider.VNPAY)) {
            return new VnpayIpnResponse("01", "Order not Found");
        }
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(payment.getSubscription().getId())
                .orElse(payment.getSubscription());

        if (!isMatchingAmount(payment, params.get("vnp_Amount"))) {
            return new VnpayIpnResponse("04", "Invalid Amount");
        }
        if (payment.getStatus() == PaymentStatus.PAID) {
            return new VnpayIpnResponse("02", "Order already confirmed");
        }
        if (isReconciliationRequired(params)) {
            markReconciliationRequired(payment, subscription);
            return new VnpayIpnResponse("00", "Confirm Success");
        }

        boolean paid = "00".equals(params.get("vnp_ResponseCode"))
                && "00".equals(params.get("vnp_TransactionStatus"));
        if (!paid) {
            if (payment.getStatus() != PaymentStatus.PENDING
                    && payment.getStatus() != PaymentStatus.RECONCILIATION_REQUIRED) {
                return new VnpayIpnResponse("02", "Order already confirmed");
            }
            markPaymentFailed(payment, subscription, "VNPAY payment failed (code " + params.get("vnp_ResponseCode") + ")");
            log.info("VNPAY IPN marked paymentId={} txRef={} as FAILED", payment.getId(), txnRef);
            return new VnpayIpnResponse("00", "Confirm Success");
        }

        if (isLateOrDuplicateConfirmation(payment, subscription)) {
            recordLateConfirmation(payment, subscription, txnRef);
            return new VnpayIpnResponse("02", "Order already confirmed");
        }

        completePaidPayment(payment, subscription);
        log.info("VNPAY IPN confirmed paymentId={} txRef={}", payment.getId(), txnRef);
        return new VnpayIpnResponse("00", "Confirm Success");
    }

    @Transactional
    public PaymentResponse processReturn(Map<String, String> params) {
        if (!vnpayService.verifySignature(params)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Invalid VNPAY signature");
        }

        String txnRef = params.get("vnp_TxnRef");
        paymentRepository.findSubscriptionIdByTransactionReference(txnRef)
                .ifPresent(subscriptionRepository::findByIdForUpdate);

        Payment payment = paymentRepository.findByTransactionReferenceForUpdate(txnRef)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", txnRef));
        if (payment.getMethod() != PaymentMethod.ONLINE
                || (payment.getProvider() != null && payment.getProvider() != PaymentProvider.VNPAY)) {
            throw new BusinessException(HttpStatus.CONFLICT, "VNPAY callback does not match a VNPAY payment");
        }
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(payment.getSubscription().getId())
                .orElse(payment.getSubscription());

        if (!isMatchingAmount(payment, params.get("vnp_Amount"))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VNPAY payment amount does not match the order");
        }
        if (payment.getStatus() == PaymentStatus.PAID) {
            return PaymentResponse.from(payment);
        }
        if (isReconciliationRequired(params)) {
            markReconciliationRequired(payment, subscription);
            return PaymentResponse.from(payment);
        }

        boolean paid = "00".equals(params.get("vnp_ResponseCode"))
                && "00".equals(params.get("vnp_TransactionStatus"));
        if (!paid) {
            if (payment.getStatus() == PaymentStatus.PENDING
                    || payment.getStatus() == PaymentStatus.RECONCILIATION_REQUIRED) {
                markPaymentFailed(payment, subscription, "VNPAY payment failed (code " + params.get("vnp_ResponseCode") + ")");
            }
            return PaymentResponse.from(payment);
        }

        if (isLateOrDuplicateConfirmation(payment, subscription)) {
            recordLateConfirmation(payment, subscription, txnRef);
            return PaymentResponse.from(payment);
        }

        completePaidPayment(payment, subscription);
        return PaymentResponse.from(payment);
    }

    private boolean isLateOrDuplicateConfirmation(Payment payment, MemberSubscription subscription) {
        return (payment.getStatus() != PaymentStatus.PENDING
                    && payment.getStatus() != PaymentStatus.RECONCILIATION_REQUIRED)
                || subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT
                || paymentRepository.existsBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PAID);
    }

    private boolean isReconciliationRequired(Map<String, String> params) {
        return "07".equals(params.get("vnp_ResponseCode"))
                || "07".equals(params.get("vnp_TransactionStatus"));
    }

    private void markReconciliationRequired(Payment payment, MemberSubscription subscription) {
        if (payment.getStatus() == PaymentStatus.RECONCILIATION_REQUIRED) {
            return;
        }
        payment.setStatus(PaymentStatus.RECONCILIATION_REQUIRED);
        payment.setFailureReason("VNPAY response code 07 requires transaction reconciliation");
        paymentRepository.save(payment);
        notificationService.createForRole(
                UserRole.MANAGER,
                NotificationType.PAYMENT_RECONCILIATION_REQUIRED,
                "VNPAY transaction requires reconciliation",
                "Payment " + payment.getId() + " for subscription " + subscription.getId()
                        + " returned code 07. Verify the transaction with VNPAY before refunding or accepting another payment."
        );
    }

    private void recordLateConfirmation(Payment payment, MemberSubscription subscription, String txnRef) {
        log.warn(
                "Ignored late VNPAY payment confirmation paymentId={} subscriptionId={} txRef={} paymentStatus={} subscriptionStatus={}",
                payment.getId(),
                subscription.getId(),
                txnRef,
                payment.getStatus(),
                subscription.getStatus()
        );
        payment.setStatus(PaymentStatus.RECONCILIATION_REQUIRED);
        String lateNote = "Late VNPAY confirmation received; refund required";
        boolean alreadyNotified = payment.getFailureReason() != null
                && payment.getFailureReason().contains(lateNote);
        payment.setFailureReason(appendFailureNote(
                payment.getFailureReason(),
                lateNote
        ));
        paymentRepository.save(payment);
        if (!alreadyNotified) {
            String message = "A late VNPAY payment for subscription " + subscription.getId()
                    + " was received after the payment closed or subscription was already settled. "
                    + "Reconcile the account and refund if needed.";
            notificationService.create(
                    subscription.getMember().getId(),
                    NotificationType.PAYMENT_FAILED,
                    "Late online payment received",
                    message
            );
            notificationService.createForRole(
                    UserRole.MANAGER,
                    NotificationType.PAYMENT_RECONCILIATION_REQUIRED,
                    "Late VNPAY payment requires reconciliation",
                    "Payment " + payment.getId() + " for subscription " + subscription.getId()
                            + " arrived after closure/settlement. Reconcile and refund if needed."
            );
        }
    }

    private void completePaidPayment(Payment payment, MemberSubscription subscription) {
        if (payment.getProvider() == null) {
            payment.setProvider(PaymentProvider.VNPAY);
        }
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(Instant.now());
        paymentRepository.save(payment);

        SubscriptionStatus status =
                memberSubscriptionService.activateAfterSuccessfulPayment(subscription.getId(), payment.getPaidAt());
        invoiceService.issueForPaidPayment(payment);

        String confirmation = status == SubscriptionStatus.SCHEDULED
                ? "Payment " + payment.getId() + " has been confirmed. Your subscription starts on "
                        + subscription.getStartDate() + "."
                : "Payment " + payment.getId() + " has been confirmed and your subscription is active.";
        notificationService.create(
                subscription.getMember().getId(),
                NotificationType.PAYMENT_CONFIRMED,
                "Payment confirmed",
                confirmation
        );
    }

    private void markPaymentFailed(Payment payment, MemberSubscription subscription, String reason) {
        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureReason(reason);
        paymentRepository.save(payment);
        notificationService.create(
                subscription.getMember().getId(),
                NotificationType.PAYMENT_FAILED,
                "Payment was not completed",
                "Your VNPAY payment for subscription " + subscription.getId()
                        + " was not completed."
        );
    }

    private boolean isMatchingAmount(Payment payment, String rawVnpAmount) {
        if (rawVnpAmount == null || rawVnpAmount.isBlank()) {
            return false;
        }
        try {
            long expected = payment.getAmount().multiply(BigDecimal.valueOf(100)).longValueExact();
            long actual = Long.parseLong(rawVnpAmount.trim());
            return expected == actual;
        } catch (NumberFormatException | ArithmeticException ex) {
            return false;
        }
    }

    private void validateReplay(Payment payment, Long memberId, Long subscriptionId) {
        boolean same = payment.getSubscription().getId().equals(subscriptionId)
                && payment.getMethod() == PaymentMethod.ONLINE
                && (payment.getProvider() == null || payment.getProvider() == PaymentProvider.VNPAY)
                && payment.getSubscription().getMember().getId().equals(memberId);
        if (!same) {
            throw new BusinessException(HttpStatus.CONFLICT, "Idempotency key was already used for another request");
        }
    }

    private String appendFailureNote(String existingReason, String note) {
        if (existingReason != null && existingReason.contains(note)) {
            return existingReason;
        }
        String combined = (existingReason == null || existingReason.isBlank())
                ? note
                : existingReason + " | " + note;
        return combined.length() > 500 ? combined.substring(0, 500) : combined;
    }

    private <T> T runInTx(TransactionTemplate template, Supplier<T> action) {
        if (template == null) {
            return action.get();
        }
        return template.execute(status -> action.get());
    }

    private String generateTxnRef() {
        return "VNP" + Instant.now().toEpochMilli()
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
    }
}
