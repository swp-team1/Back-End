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
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.dto.SePayWebhookRequest;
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
import java.util.Optional;

@Service
public class PaymentTransactionService {

    private static final Logger log = LoggerFactory.getLogger(PaymentTransactionService.class);

    private final PaymentRepository paymentRepository;
    private final AuditLogRepository auditLogRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final SePayGateway sepayGateway;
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
            SePayGateway sepayGateway,
            InvoiceService invoiceService,
            NotificationService notificationService,
            MemberSubscriptionService memberSubscriptionService) {
        this.paymentRepository = paymentRepository;
        this.auditLogRepository = auditLogRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.sepayGateway = sepayGateway;
        this.invoiceService = invoiceService;
        this.notificationService = notificationService;
        this.memberSubscriptionService = memberSubscriptionService;
    }

    @Transactional
    public OnlineCheckoutResult createOnlineCheckout(Long memberId, CreateOnlineCheckoutRequest request) {
        Payment existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            validateReplay(existing, memberId, request.subscriptionId(), PaymentMethod.ONLINE, PaymentProvider.SEPAY);
            Long subscriptionId = existing.getSubscription().getId();
            Long paymentId = existing.getId();
            subscriptionRepository.findByIdForUpdate(subscriptionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
            Payment lockedPayment = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
            if (lockedPayment.getStatus() != PaymentStatus.PENDING || lockedPayment.getCheckoutUrl() != null) {
                return new OnlineCheckoutResult(PaymentResponse.from(lockedPayment), true);
            }
            return populateSepayCheckout(lockedPayment);
        }

        MemberSubscription subscription = getPendingSubscription(request.subscriptionId());
        if (!Objects.equals(subscription.getMember().getId(), memberId)) {
            throw new ResourceNotFoundException("Subscription", request.subscriptionId());
        }
        existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            validateReplay(existing, memberId, request.subscriptionId(), PaymentMethod.ONLINE, PaymentProvider.SEPAY);
            Long paymentId = existing.getId();
            Payment lockedPayment = paymentRepository.findByIdForUpdate(paymentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
            if (lockedPayment.getStatus() != PaymentStatus.PENDING || lockedPayment.getCheckoutUrl() != null) {
                return new OnlineCheckoutResult(PaymentResponse.from(lockedPayment), true);
            }
            return populateSepayCheckout(lockedPayment);
        }
        rejectConflictingPayments(subscription.getId());

        if (!sepayGateway.isConfigured()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "SePay is not fully configured");
        }

        Payment payment = newPayment(
                subscription,
                PaymentMethod.ONLINE,
                PaymentProvider.SEPAY,
                request.idempotencyKey(),
                userRepository.findByIdAndDeletedAtIsNull(memberId)
                        .orElseThrow(() -> new ResourceNotFoundException("User", memberId))
        );
        payment = paymentRepository.saveAndFlush(payment);
        return populateSepayCheckout(payment);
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
    public void processSepayWebhook(SePayWebhookRequest request, String authorizationHeader) {
        if (request == null || !sepayGateway.verifyWebhook(authorizationHeader)) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid SePay webhook authorization");
        }
        if (!"in".equalsIgnoreCase(request.transferType())) {
            log.debug("Ignored non-incoming SePay transfer transferType={} id={}", request.transferType(), request.id());
            return;
        }
        if (request.transferAmount() == null || request.transferAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "SePay webhook has an invalid transferAmount");
        }

        Optional<Long> extractedPaymentId = sepayGateway.extractPaymentId(request);
        if (extractedPaymentId.isEmpty()) {
            log.warn("Ignored SePay transfer id={} without a matching payment code", request.id());
            return;
        }
        Long paymentId = extractedPaymentId.get();

        // Acquire locks in canonical MemberSubscription -> Payment order to prevent deadlocks.
        paymentRepository.findSubscriptionIdById(paymentId)
                .ifPresent(subscriptionRepository::findByIdForUpdate);

        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(payment.getSubscription().getId())
                .orElse(payment.getSubscription());

        if (payment.getMethod() != PaymentMethod.ONLINE) {
            throw new BusinessException(HttpStatus.CONFLICT, "SePay webhook does not match an online payment");
        }
        if (payment.getProvider() != null && payment.getProvider() != PaymentProvider.SEPAY) {
            throw new BusinessException(HttpStatus.CONFLICT, "SePay webhook does not match a SePay payment");
        }
        if (payment.getAmount().compareTo(request.transferAmount()) != 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "SePay payment amount does not match the order");
        }
        if (payment.getStatus() == PaymentStatus.PAID) {
            return;
        }

        String bankReference = sepayGateway.resolveBankReference(request);
        if (bankReference != null
                && paymentRepository.existsByTransactionReferenceAndIdNot(bankReference, payment.getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "SePay transaction reference was already used");
        }

        Instant now = Instant.now();
        boolean paymentClosed = payment.getStatus() != PaymentStatus.PENDING;
        boolean paymentExpired = payment.getExpiresAt() != null && !payment.getExpiresAt().isAfter(now);
        boolean subscriptionNeedsReconciliation = paymentRepository.existsBySubscriptionIdAndStatus(
                subscription.getId(),
                PaymentStatus.RECONCILIATION_REQUIRED
        );
        boolean subscriptionAlreadyHandled = subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT
                || paymentRepository.existsBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PAID)
                || subscriptionNeedsReconciliation;
        if (paymentClosed || paymentExpired || subscriptionAlreadyHandled) {
            log.warn(
                    "Ignored late/conflicting SePay confirmation paymentId={} subscriptionId={} paymentStatus={} expired={} subscriptionStatus={} reconciliationRequired={}",
                    payment.getId(),
                    subscription.getId(),
                    payment.getStatus(),
                    paymentExpired,
                    subscription.getStatus(),
                    subscriptionNeedsReconciliation
            );
            payment.setStatus(PaymentStatus.RECONCILIATION_REQUIRED);
            String lateNote = "Late SePay confirmation received; refund required";
            boolean alreadyNotified = payment.getFailureReason() != null
                    && payment.getFailureReason().contains(lateNote);
            if (paymentExpired) {
                payment.setFailureReason(appendFailureNote(payment.getFailureReason(), "Payment expired"));
            }
            if (subscriptionNeedsReconciliation) {
                payment.setFailureReason(appendFailureNote(
                        payment.getFailureReason(),
                        "Subscription has another payment requiring reconciliation"
                ));
            }
            payment.setFailureReason(appendFailureNote(payment.getFailureReason(), lateNote));
            if (bankReference != null) {
                payment.setTransactionReference(bankReference);
            }
            paymentRepository.save(payment);
            if (!alreadyNotified) {
                String message = "A late SePay payment for subscription " + subscription.getId()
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
            payment.setProvider(PaymentProvider.SEPAY);
        }
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(now);
        if (bankReference != null) {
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

    private OnlineCheckoutResult populateSepayCheckout(Payment payment) {
        if (payment.getProvider() == null) {
            payment.setProvider(PaymentProvider.SEPAY);
        }
        if (payment.getExpiresAt() == null) {
            payment.setExpiresAt(Instant.now().plus(Duration.ofMinutes(Math.max(1L, pendingExpirationMinutes))));
        }
        if (payment.getTransactionReference() == null || payment.getTransactionReference().isBlank()) {
            payment.setTransactionReference(sepayGateway.paymentCodeFor(payment.getId()));
        }
        payment.setCheckoutUrl(sepayGateway.buildCheckoutQrUrl(payment.getId(), payment.getAmount()));
        paymentRepository.save(payment);
        return new OnlineCheckoutResult(PaymentResponse.from(payment), true);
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
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription already has a paid payment");
        }
        if (paymentRepository.existsBySubscriptionIdAndStatus(subscriptionId, PaymentStatus.PENDING)) {
            throw new BusinessException(HttpStatus.CONFLICT, "A pending payment already exists for this subscription");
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

    public record OnlineCheckoutResult(PaymentResponse payment, boolean checkoutReady) {
    }
}
