package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.audit.entity.AuditLog;
import fpt.sportcentermanagement.modules.audit.repository.AuditLogRepository;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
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
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

@Service
public class PaymentTransactionService {

    private static final Logger log = LoggerFactory.getLogger(PaymentTransactionService.class);

    private final PaymentRepository paymentRepository;
    private final AuditLogRepository auditLogRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final PayosGateway payosGateway;
    private final InvoiceService invoiceService;
    private final NotificationService notificationService;
    private final MemberSubscriptionService memberSubscriptionService;

    @Value("${app.payment.pending-expiration-minutes:15}")
    private long pendingExpirationMinutes = 15;

    public PaymentTransactionService(
            PaymentRepository paymentRepository,
            AuditLogRepository auditLogRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            PayosGateway payosGateway,
            InvoiceService invoiceService,
            NotificationService notificationService,
            MemberSubscriptionService memberSubscriptionService) {
        this.paymentRepository = paymentRepository;
        this.auditLogRepository = auditLogRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.payosGateway = payosGateway;
        this.invoiceService = invoiceService;
        this.notificationService = notificationService;
        this.memberSubscriptionService = memberSubscriptionService;
    }

    @Transactional
    public OnlineCheckoutResult createOnlineCheckout(Long memberId, CreateOnlineCheckoutRequest request) {
        Payment existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            validateReplay(existing, memberId, request.subscriptionId(), PaymentMethod.ONLINE, PaymentProvider.PAYOS);
            Long subscriptionId = existing.getSubscription().getId();
            Long paymentId = existing.getId();
            MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
            Payment lockedPayment = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
            if (lockedPayment.getStatus() != PaymentStatus.PENDING || lockedPayment.getCheckoutUrl() != null) {
                return new OnlineCheckoutResult(PaymentResponse.from(lockedPayment), true);
            }
            return createOrRecoverCheckout(lockedPayment, subscription);
        }

        MemberSubscription subscription = getPendingSubscription(request.subscriptionId());
        if (!Objects.equals(subscription.getMember().getId(), memberId)) {
            throw new ResourceNotFoundException("Subscription", request.subscriptionId());
        }
        existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            validateReplay(existing, memberId, request.subscriptionId(), PaymentMethod.ONLINE, PaymentProvider.PAYOS);
            Long paymentId = existing.getId();
            Payment lockedPayment = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
            if (lockedPayment.getStatus() != PaymentStatus.PENDING || lockedPayment.getCheckoutUrl() != null) {
                return new OnlineCheckoutResult(PaymentResponse.from(lockedPayment), true);
            }
            return createOrRecoverCheckout(lockedPayment, subscription);
        }
        rejectConflictingPayments(subscription.getId());

        Payment payment = newPayment(
                subscription,
                PaymentMethod.ONLINE,
                PaymentProvider.PAYOS,
                request.idempotencyKey(),
                userRepository.findByIdAndDeletedAtIsNull(memberId)
                        .orElseThrow(() -> new ResourceNotFoundException("User", memberId))
        );
        payment = paymentRepository.saveAndFlush(payment);
        return createOrRecoverCheckout(payment, subscription);
    }

    @Transactional
    public PaymentResponse recordOfflinePayment(Long staffId, RecordOfflinePaymentRequest request) {
        Payment existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            validateReplay(existing, staffId, request.subscriptionId(), request.paymentMethod(), null);
            return PaymentResponse.from(existing);
        }
        if (request.paymentMethod() != PaymentMethod.CASH
                && request.paymentMethod() != PaymentMethod.BANK_TRANSFER) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Offline payments must use CASH or BANK_TRANSFER");
        }

        MemberSubscription subscription = getPendingSubscription(request.subscriptionId());
        existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            validateReplay(existing, staffId, request.subscriptionId(), request.paymentMethod(), null);
            return PaymentResponse.from(existing);
        }
        rejectConflictingPayments(subscription.getId());
        var staff = userRepository.findByIdAndDeletedAtIsNull(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("User", staffId));
        Payment payment = newPayment(subscription, request.paymentMethod(), null, request.idempotencyKey(), staff);
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(Instant.now());
        payment.setReceivedBy(staff);
        payment = paymentRepository.saveAndFlush(payment);
        AuditLog auditLog = new AuditLog();
        auditLog.setActor(staff);
        auditLog.setAction("RECORD_OFFLINE_PAYMENT");
        auditLog.setEntityType("Payment");
        auditLog.setEntityId(payment.getId());
        auditLog.setOldData(Map.of("status", PaymentStatus.PENDING.name()));
        auditLog.setNewData(Map.of(
                "status", PaymentStatus.PAID.name(),
                "paymentMethod", payment.getMethod().name(),
                "amount", payment.getAmount().toPlainString(),
                "receivedById", staffId
        ));
        auditLogRepository.save(auditLog);
        completeSuccessfulPayment(payment, subscription);
        return PaymentResponse.from(payment);
    }

    @Transactional
    public void processPayosWebhook(PayosWebhookRequest request) {
        if (request == null || !payosGateway.verifyWebhook(request.data(), request.signature())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Invalid PayOS webhook signature");
        }
        Long orderCode = toLong(request.data().get("orderCode"), "orderCode");
        long amount = toLong(request.data().get("amount"), "amount");

        // Acquire locks in canonical MemberSubscription -> Payment order when subscriptionId is available
        paymentRepository.findSubscriptionIdById(orderCode)
                .ifPresent(subscriptionRepository::findByIdForUpdate);

        Payment payment = paymentRepository.findByIdForUpdate(orderCode)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", orderCode));
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(payment.getSubscription().getId())
                .orElse(payment.getSubscription());

        if (payment.getMethod() != PaymentMethod.ONLINE) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS webhook does not match an online payment");
        }
        if (payment.getProvider() != null && payment.getProvider() != PaymentProvider.PAYOS) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS webhook does not match a PayOS payment");
        }
        if (payment.getAmount().compareTo(BigDecimal.valueOf(amount)) != 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS payment amount does not match the order");
        }
        String currency = stringValue(request.data().get("currency"));
        if (currency != null && !"VND".equals(currency)) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS payment currency does not match VND");
        }
        String paymentLinkId = stringValue(request.data().get("paymentLinkId"));
        if (paymentLinkId != null && payment.getTransactionReference() != null
                && !payment.getTransactionReference().equals(paymentLinkId)
                && payment.getStatus() != PaymentStatus.PAID) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS webhook does not match the payment link");
        }
        if (payment.getStatus() == PaymentStatus.PAID) {
            return;
        }

        boolean paid = Boolean.TRUE.equals(request.success())
                && "00".equals(request.code())
                && "00".equals(stringValue(request.data().get("code")));
        if (!paid) {
            if (payment.getStatus() != PaymentStatus.PENDING) {
                return;
            }
            if (paymentLinkId != null && payment.getTransactionReference() == null) {
                payment.setTransactionReference(paymentLinkId);
            }
            if (!payosGateway.isCheckoutClosed(payment.getId(), payment.getAmount(), paymentLinkId)) {
                paymentRepository.save(payment);
                return;
            }
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("PayOS payment was not completed");
            payment.setCancelledAt(Instant.now());
            paymentRepository.save(payment);
            notificationService.create(
                    subscription.getMember().getId(),
                    NotificationType.PAYMENT_FAILED,
                    "Payment was not completed",
                    "Your online payment for subscription " + subscription.getId()
                            + " was not completed."
            );
            return;
        }

        boolean paymentAwaitingPayosSettlement = payment.getStatus() == PaymentStatus.RECONCILIATION_REQUIRED
                && payment.getFailureReason() != null
                && payment.getFailureReason().startsWith("PayOS reports that the payment was already completed");
        boolean paymentClosed = payment.getStatus() != PaymentStatus.PENDING && !paymentAwaitingPayosSettlement;
        boolean subscriptionAlreadyHandled = subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT
                || paymentRepository.existsBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PAID);
        if (paymentClosed || subscriptionAlreadyHandled) {
            log.warn(
                    "Ignored late PayOS payment confirmation paymentId={} subscriptionId={} paymentStatus={} subscriptionStatus={}",
                    payment.getId(),
                    subscription.getId(),
                    payment.getStatus(),
                    subscription.getStatus()
            );
            payment.setStatus(PaymentStatus.RECONCILIATION_REQUIRED);
            String lateNote = "Late PayOS confirmation received; refund required";
            boolean alreadyNotified = payment.getFailureReason() != null
                    && payment.getFailureReason().contains(lateNote);
            payment.setFailureReason(appendFailureNote(
                    payment.getFailureReason(),
                    lateNote
            ));
            paymentRepository.save(payment);
            if (!alreadyNotified) {
                String message = "A late PayOS payment for subscription " + subscription.getId()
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
                        "Late payment requires reconciliation",
                        "Payment " + payment.getId() + " for subscription " + subscription.getId()
                                + " arrived after closure/settlement. Reconcile and refund if needed."
                );
            }
            return;
        }

        if (payment.getProvider() == null) {
            payment.setProvider(PaymentProvider.PAYOS);
        }
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(Instant.now());
        String bankReference = stringValue(request.data().get("reference"));
        if (bankReference != null && !bankReference.isBlank()) {
            payment.setTransactionReference(bankReference);
        }
        paymentRepository.save(payment);
        completeSuccessfulPayment(payment, subscription);
    }

    private void completeSuccessfulPayment(Payment payment, MemberSubscription subscription) {
        SubscriptionStatus subscriptionStatus =
                memberSubscriptionService.activateAfterSuccessfulPayment(subscription.getId(), payment.getPaidAt());
        invoiceService.issueForPaidPayment(payment);
        String confirmation = subscriptionStatus == SubscriptionStatus.SCHEDULED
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

    private OnlineCheckoutResult createOrRecoverCheckout(Payment payment, MemberSubscription subscription) {
        if (payment.getProvider() == null) {
            payment.setProvider(PaymentProvider.PAYOS);
        }
        if (payment.getExpiresAt() == null) {
            payment.setExpiresAt(Instant.now().plus(Duration.ofMinutes(Math.max(1L, pendingExpirationMinutes))));
        }
        try {
            var existingCheckout = payosGateway.findCheckout(payment.getId(), payment.getAmount());
            if (existingCheckout.isEmpty()
                    && (payment.getTransactionReference() != null || payment.getCheckoutUrl() != null)) {
                return new OnlineCheckoutResult(PaymentResponse.from(payment), false);
            }
            PayosGateway.CheckoutLink checkout = existingCheckout.orElseGet(() -> payosGateway.createCheckout(
                    payment.getId(),
                    payment.getAmount(),
                    subscription.getMembershipPackage().getName(),
                    payment.getExpiresAt()
            ));
            payment.setTransactionReference(checkout.paymentLinkId());
            if ("PAID".equalsIgnoreCase(checkout.status())) {
                payment.setStatus(PaymentStatus.RECONCILIATION_REQUIRED);
                payment.setFailureReason("PayOS reports that the payment was already completed");
                paymentRepository.save(payment);
                notificationService.createForRole(
                        UserRole.MANAGER,
                        NotificationType.PAYMENT_RECONCILIATION_REQUIRED,
                        "PayOS payment requires reconciliation",
                        "PayOS reports payment " + payment.getId() + " as paid while the local record is not settled. "
                                + "Verify the transaction before allowing another payment."
                );
                return new OnlineCheckoutResult(PaymentResponse.from(payment), false);
            }
            if ("CANCELLED".equalsIgnoreCase(checkout.status())
                    || "EXPIRED".equalsIgnoreCase(checkout.status())) {
                payment.setStatus(PaymentStatus.FAILED);
                payment.setCancelledAt(Instant.now());
                payment.setFailureReason("PayOS payment link is " + checkout.status().toLowerCase());
                paymentRepository.save(payment);
                notificationService.create(
                        subscription.getMember().getId(),
                        NotificationType.PAYMENT_FAILED,
                        "Payment was not completed",
                        "Your online payment for subscription " + subscription.getId()
                                + " was not completed."
                );
                return new OnlineCheckoutResult(PaymentResponse.from(payment), true);
            }
            payment.setCheckoutUrl(checkout.checkoutUrl());
            paymentRepository.save(payment);
            return new OnlineCheckoutResult(PaymentResponse.from(payment), true);
        } catch (BusinessException ex) {
            if (ex.getStatus() != HttpStatus.BAD_GATEWAY) {
                throw ex;
            }
            return new OnlineCheckoutResult(PaymentResponse.from(payment), false);
        }
    }

    private MemberSubscription getPendingSubscription(Long subscriptionId) {
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
        if (subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not awaiting payment");
        }
        return subscription;
    }

    private void rejectConflictingPayments(Long subscriptionId) {
        if (paymentRepository.existsBySubscriptionIdAndStatus(subscriptionId, PaymentStatus.PAID)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Subscription already has a paid payment"
            );
        }
        if (paymentRepository.existsBySubscriptionIdAndStatus(subscriptionId, PaymentStatus.PENDING)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "A pending payment already exists for this subscription"
            );
        }
        if (paymentRepository.existsBySubscriptionIdAndStatus(
                subscriptionId,
                PaymentStatus.RECONCILIATION_REQUIRED
        )) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "A payment for this subscription requires gateway reconciliation"
            );
        }
    }

    private Payment newPayment(
            MemberSubscription subscription,
            PaymentMethod method,
            PaymentProvider provider,
            String idempotencyKey,
            fpt.sportcentermanagement.modules.user.entity.User createdBy) {
        Payment payment = new Payment();
        payment.setSubscription(subscription);
        payment.setAmount(subscription.getPriceAtPurchase());
        payment.setMethod(method);
        payment.setProvider(provider);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setIdempotencyKey(idempotencyKey);
        payment.setCreatedBy(createdBy);
        if (method == PaymentMethod.ONLINE) {
            payment.setExpiresAt(Instant.now().plus(Duration.ofMinutes(Math.max(1L, pendingExpirationMinutes))));
        }
        return payment;
    }

    private void validateReplay(
            Payment payment,
            Long actorId,
            Long subscriptionId,
            PaymentMethod method,
            PaymentProvider expectedProvider) {
        boolean sameRequest = payment.getSubscription().getId().equals(subscriptionId)
                && payment.getMethod() == method;
        if (expectedProvider != null && payment.getProvider() != null && payment.getProvider() != expectedProvider) {
            sameRequest = false;
        }
        if (method == PaymentMethod.ONLINE) {
            sameRequest = sameRequest && payment.getSubscription().getMember().getId().equals(actorId);
        }
        if (!sameRequest) {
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

    private Long toLong(Object value, String field) {
        try {
            if (value == null) {
                throw new NumberFormatException("missing");
            }
            return new BigDecimal(String.valueOf(value)).longValueExact();
        } catch (NumberFormatException | ArithmeticException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "PayOS webhook has an invalid " + field);
        }
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    public record OnlineCheckoutResult(PaymentResponse payment, boolean checkoutReady) {
    }
}
