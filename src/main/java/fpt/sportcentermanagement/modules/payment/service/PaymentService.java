package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.common.response.PagedResponse;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.payment.dto.CreateOnlineCheckoutRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.PayosWebhookRequest;
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class PaymentService {

    private static final int MAX_EXCEL_EXPORT_ROWS = 10_000;

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final PaymentTransactionService transactionService;
    private final NotificationService notificationService;
    private final PaymentExportService paymentExportService;
    private final PayosGateway payosGateway;
    private final long pendingExpirationMinutes;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentTransactionService transactionService,
            NotificationService notificationService,
            PaymentExportService paymentExportService,
            @Value("${app.payment.pending-expiration-minutes:15}") long pendingExpirationMinutes) {
        this(
                paymentRepository,
                null,
                transactionService,
                notificationService,
                paymentExportService,
                null,
                pendingExpirationMinutes
        );
    }

    @Autowired
    public PaymentService(
            PaymentRepository paymentRepository,
            MemberSubscriptionRepository subscriptionRepository,
            PaymentTransactionService transactionService,
            NotificationService notificationService,
            PaymentExportService paymentExportService,
            PayosGateway payosGateway,
            @Value("${app.payment.pending-expiration-minutes:15}") long pendingExpirationMinutes) {
        this.paymentRepository = paymentRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.transactionService = transactionService;
        this.notificationService = notificationService;
        this.paymentExportService = paymentExportService;
        this.payosGateway = payosGateway;
        this.pendingExpirationMinutes = Math.max(1L, pendingExpirationMinutes);
    }

    public PaymentResponse createOnlineCheckout(Long memberId, CreateOnlineCheckoutRequest request) {
        PaymentTransactionService.OnlineCheckoutResult result;
        try {
            result = transactionService.createOnlineCheckout(memberId, request);
        } catch (DataIntegrityViolationException ex) {
            result = transactionService.createOnlineCheckout(memberId, request);
        }
        return result.payment();
    }

    public PaymentResponse recordOfflinePayment(Long staffId, RecordOfflinePaymentRequest request) {
        Payment existing = paymentRepository.findByIdempotencyKey(request.idempotencyKey()).orElse(null);
        if (existing != null) {
            return replay(existing, staffId, request.subscriptionId(), request.paymentMethod());
        }
        try {
            return transactionService.recordOfflinePayment(staffId, request);
        } catch (DataIntegrityViolationException ex) {
            Payment concurrent = paymentRepository.findByIdempotencyKey(request.idempotencyKey())
                    .orElseThrow(() -> ex);
            return replay(concurrent, staffId, request.subscriptionId(), request.paymentMethod());
        }
    }

    public void processPayosWebhook(PayosWebhookRequest request) {
        transactionService.processPayosWebhook(request);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> listForMember(Long memberId) {
        return paymentRepository.findBySubscriptionMemberIdOrderByCreatedAtDesc(memberId)
                .stream()
                .map(PaymentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PagedResponse<PaymentResponse> listAll(
            PaymentStatus status,
            PaymentMethod method,
            Long memberId,
            Instant from,
            Instant through,
            Pageable pageable) {
        Specification<Payment> spec = buildSpec(status, method, memberId, from, through);
        Page<PaymentResponse> page = paymentRepository.findAll(spec, pageable).map(PaymentResponse::from);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public byte[] exportPaymentsExcel(
            PaymentStatus status,
            PaymentMethod method,
            Long memberId,
            Instant from,
            Instant through) {
        Specification<Payment> spec = buildSpec(status, method, memberId, from, through);
        Page<Payment> page = paymentRepository.findAll(
                spec,
                PageRequest.of(0, MAX_EXCEL_EXPORT_ROWS + 1, Sort.by(Sort.Order.desc("createdAt")))
        );
        if (page.getTotalElements() > MAX_EXCEL_EXPORT_ROWS) {
            throw new BusinessException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "Excel export is limited to " + MAX_EXCEL_EXPORT_ROWS + " payments; narrow the filters"
            );
        }
        List<PaymentResponse> items = page.getContent()
                .stream()
                .map(PaymentResponse::from)
                .toList();
        return paymentExportService.exportPaymentsExcel(items);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(Long actorId, UserRole role, Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        if (!isStaff(role) && !payment.getSubscription().getMember().getId().equals(actorId)) {
            throw new ResourceNotFoundException("Payment", paymentId);
        }
        return PaymentResponse.from(payment);
    }

    @Transactional
    public PaymentResponse cancelPendingPayment(Long actorId, UserRole role, Long paymentId, String reason) {
        lockSubscriptionIfPresent(paymentId);
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        if (!isStaff(role) && !payment.getSubscription().getMember().getId().equals(actorId)) {
            throw new ResourceNotFoundException("Payment", paymentId);
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new BusinessException(HttpStatus.CONFLICT, "Only pending payments can be cancelled");
        }
        String effectiveReason = reason != null && !reason.isBlank() ? reason.trim() : "Cancelled";
        if (isVnpayPayment(payment)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "VNPAY cannot be cancelled locally; wait for its callback or reconcile with the gateway"
            );
        }
        if (isPayosPayment(payment)) {
            if (payosGateway == null) {
                throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PayOS cancellation is unavailable");
            }
            PayosGateway.CancelOutcome outcome = payosGateway.cancelPayment(payment.getId(), effectiveReason);
            if (outcome == PayosGateway.CancelOutcome.ALREADY_PAID) {
                markPayosReconciliation(payment, "PayOS reports that the payment was already completed");
                return PaymentResponse.from(payment);
            }
            if (outcome == PayosGateway.CancelOutcome.SKIPPED_UNCONFIGURED) {
                throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "PayOS is not fully configured");
            }
            if (outcome != PayosGateway.CancelOutcome.CANCELLED
                    && outcome != PayosGateway.CancelOutcome.ALREADY_CLOSED) {
                throw new BusinessException(
                        HttpStatus.BAD_GATEWAY,
                        "PayOS did not confirm that the payment link is closed"
                );
            }
        }
        payment.setStatus(PaymentStatus.FAILED);
        payment.setCancelledAt(Instant.now());
        payment.setFailureReason(effectiveReason);
        Payment saved = paymentRepository.save(payment);
        return PaymentResponse.from(saved);
    }

    @Scheduled(cron = "${app.payment.expiry-cron:0 */5 * * * *}")
    @Transactional
    public int expirePendingPayments() {
        Instant now = Instant.now();
        Instant fallbackCutoff = now.minus(Duration.ofMinutes(pendingExpirationMinutes));
        List<Long> expiredIds = paymentRepository.findExpiredPendingIds(PaymentStatus.PENDING, now, fallbackCutoff);
        int expiredCount = 0;
        for (Long id : expiredIds) {
            lockSubscriptionIfPresent(id);
            Payment payment = paymentRepository.findByIdForUpdate(id).orElse(null);
            if (payment == null || payment.getStatus() != PaymentStatus.PENDING) {
                continue;
            }
            if (isVnpayPayment(payment)) {
                payment.setStatus(PaymentStatus.RECONCILIATION_REQUIRED);
                payment.setFailureReason("VNPAY payment expired without a confirmed terminal callback");
                paymentRepository.save(payment);
                notificationService.createForRole(
                        UserRole.MANAGER,
                        NotificationType.PAYMENT_RECONCILIATION_REQUIRED,
                        "VNPAY payment requires reconciliation",
                        "VNPAY payment " + payment.getId() + " expired without a confirmed terminal callback. "
                                + "Verify its status with VNPAY before allowing another payment."
                );
                expiredCount++;
                continue;
            }
            if (isPayosPayment(payment)) {
                if (payosGateway == null) {
                    log.warn("Skipped expiring PayOS paymentId={} because gateway is unavailable", payment.getId());
                    continue;
                }
                try {
                    PayosGateway.CancelOutcome outcome = payosGateway.cancelPayment(payment.getId(), "Payment expired");
                    if (outcome == PayosGateway.CancelOutcome.ALREADY_PAID) {
                        log.warn("Skipped expiring PayOS paymentId={} because gateway reports PAID", payment.getId());
                        markPayosReconciliation(payment, "PayOS reports that the payment was already completed");
                        expiredCount++;
                        continue;
                    }
                    if (outcome != PayosGateway.CancelOutcome.CANCELLED
                            && outcome != PayosGateway.CancelOutcome.ALREADY_CLOSED) {
                        log.warn("Skipped expiring PayOS paymentId={} because gateway did not confirm closure", payment.getId());
                        continue;
                    }
                } catch (RuntimeException ex) {
                    log.warn("Failed to sync PayOS cancellation on expiry for paymentId={}: {}", payment.getId(), ex.getMessage());
                    continue;
                }
            }
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Payment expired");
            paymentRepository.save(payment);
            notificationService.create(
                    payment.getSubscription().getMember().getId(),
                    NotificationType.PAYMENT_FAILED,
                    "Payment expired",
                    "Pending payment " + payment.getId() + " expired. You may initiate a new payment."
            );
            expiredCount++;
        }
        return expiredCount;
    }

    private void lockSubscriptionIfPresent(Long paymentId) {
        if (subscriptionRepository == null) {
            return;
        }
        paymentRepository.findSubscriptionIdById(paymentId)
                .ifPresent(subscriptionRepository::findByIdForUpdate);
    }

    private boolean isPayosPayment(Payment payment) {
        if (payment.getMethod() != PaymentMethod.ONLINE) {
            return false;
        }
        if (payment.getProvider() != null) {
            return payment.getProvider() == PaymentProvider.PAYOS;
        }
        String txRef = payment.getTransactionReference();
        if (txRef != null && txRef.toUpperCase(Locale.ROOT).startsWith("VNP")) {
            return false;
        }
        String url = payment.getCheckoutUrl();
        return url == null || !url.toLowerCase(Locale.ROOT).contains("vnp");
    }

    private boolean isVnpayPayment(Payment payment) {
        if (payment.getMethod() != PaymentMethod.ONLINE) {
            return false;
        }
        if (payment.getProvider() != null) {
            return payment.getProvider() == PaymentProvider.VNPAY;
        }
        String txRef = payment.getTransactionReference();
        if (txRef != null && txRef.toUpperCase(Locale.ROOT).startsWith("VNP")) {
            return true;
        }
        String url = payment.getCheckoutUrl();
        return url != null && url.toLowerCase(Locale.ROOT).contains("vnp");
    }

    private void markPayosReconciliation(Payment payment, String reason) {
        payment.setStatus(PaymentStatus.RECONCILIATION_REQUIRED);
        payment.setFailureReason(reason);
        paymentRepository.save(payment);
        notificationService.createForRole(
                UserRole.MANAGER,
                NotificationType.PAYMENT_RECONCILIATION_REQUIRED,
                "PayOS payment requires reconciliation",
                "PayOS reports payment " + payment.getId() + " as paid while the local record is not settled. "
                        + "Verify the transaction before allowing another payment."
        );
    }

    private Specification<Payment> buildSpec(
            PaymentStatus status,
            PaymentMethod method,
            Long memberId,
            Instant from,
            Instant through) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (method != null) {
                predicates.add(cb.equal(root.get("method"), method));
            }
            if (memberId != null) {
                predicates.add(cb.equal(root.get("subscription").get("member").get("id"), memberId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (through != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), through));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private PaymentResponse replay(
            Payment payment,
            Long actorId,
            Long subscriptionId,
            PaymentMethod method) {
        boolean sameRequest = payment.getSubscription().getId().equals(subscriptionId)
                && payment.getMethod() == method;
        if (method == PaymentMethod.ONLINE) {
            sameRequest = sameRequest && payment.getSubscription().getMember().getId().equals(actorId);
        }
        if (!sameRequest) {
            throw new BusinessException(HttpStatus.CONFLICT, "Idempotency key was already used for another request");
        }
        return PaymentResponse.from(payment);
    }

    private boolean isStaff(UserRole role) {
        return role == UserRole.MANAGER || role == UserRole.RECEPTIONIST;
    }
}
