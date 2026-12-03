package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BadRequestException;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import fpt.sportcentermanagement.modules.payment.dto.PayOsCheckoutLink;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.RecordPaymentRequest;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

@Service
public class PaymentTransactionService {

    private final PaymentRepository paymentRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final InvoiceService invoiceService;
    private final MemberSubscriptionService memberSubscriptionService;
    private final Clock clock;

    public PaymentTransactionService(
            PaymentRepository paymentRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            InvoiceService invoiceService,
            MemberSubscriptionService memberSubscriptionService,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.invoiceService = invoiceService;
        this.memberSubscriptionService = memberSubscriptionService;
        this.clock = clock;
    }

    @Transactional
    public PaymentResponse recordOfflinePayment(Long actorId, RecordPaymentRequest request) {
        User actor = findActiveUser(actorId);
        if (actor.getRole() != UserRole.RECEPTIONIST && actor.getRole() != UserRole.CENTER_MANAGER) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Only front-desk staff can record an offline payment");
        }
        if (request.paymentMethod() == PaymentMethod.ONLINE) {
            throw new BadRequestException("Online payments must be initiated through the PayOS checkout");
        }

        Payment existing = findIdempotentPayment(request, actorId);
        if (existing != null) {
            if (existing.getStatus() != PaymentStatus.PAID) {
                throw new BusinessException(HttpStatus.CONFLICT, "Idempotency key belongs to a non-paid payment");
            }
            return toResponse(existing);
        }

        MemberSubscription subscription = findLockedSubscription(request.subscriptionId());
        ensurePendingSubscription(subscription);
        ensureExactAmount(request.amount(), subscription);
        if (paymentRepository.existsBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PAID)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription has already been paid");
        }
        if (!paymentRepository.findBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PENDING).isEmpty()) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Cancel the pending online payment before recording an offline payment"
            );
        }

        Payment payment = new Payment();
        payment.setSubscription(subscription);
        payment.setAmount(subscription.getPriceAtPurchase());
        payment.setPaymentMethod(request.paymentMethod());
        payment.setStatus(PaymentStatus.PAID);
        payment.setCreatedBy(actor);
        payment.setConfirmedBy(actor);
        payment.setPaidAt(clock.instant());
        payment.setIdempotencyKey(normalizeIdempotencyKey(request.idempotencyKey()));
        paymentRepository.saveAndFlush(payment);

        invoiceService.issueForPaidPayment(payment);
        memberSubscriptionService.activateAfterSuccessfulPayment(subscription.getId());
        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse createOnlinePaymentIntent(Long memberId, RecordPaymentRequest request) {
        User member = findMember(memberId);
        if (request.paymentMethod() != PaymentMethod.ONLINE) {
            throw new BadRequestException("PayOS checkout requires paymentMethod ONLINE");
        }
        String idempotencyKey = normalizeIdempotencyKey(request.idempotencyKey());
        if (idempotencyKey == null) {
            throw new BadRequestException("An idempotencyKey is required for online payment");
        }

        Payment existing = findIdempotentPayment(request, memberId);
        if (existing != null) {
            if (existing.getStatus() == PaymentStatus.CANCELLED || existing.getStatus() == PaymentStatus.FAILED) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "This payment attempt is closed; use a new idempotencyKey"
                );
            }
            return toResponse(existing);
        }

        MemberSubscription subscription = findLockedSubscription(request.subscriptionId());
        if (!subscription.getMember().getId().equals(member.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Subscription does not belong to this member");
        }
        ensurePendingSubscription(subscription);
        ensureExactAmount(request.amount(), subscription);
        ensureWholeVndAmount(subscription.getPriceAtPurchase());
        if (paymentRepository.existsBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PAID)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription has already been paid");
        }
        if (!paymentRepository.findBySubscriptionIdAndStatus(subscription.getId(), PaymentStatus.PENDING).isEmpty()) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "A payment attempt is already pending for this subscription"
            );
        }

        Payment payment = new Payment();
        payment.setSubscription(subscription);
        payment.setAmount(subscription.getPriceAtPurchase());
        payment.setPaymentMethod(PaymentMethod.ONLINE);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setCreatedBy(member);
        payment.setIdempotencyKey(idempotencyKey);
        paymentRepository.saveAndFlush(payment);
        return toResponse(payment);
    }

    @Transactional
    public PaymentResponse attachPayOsCheckoutLink(Long paymentId, PayOsCheckoutLink checkoutLink) {
        Payment payment = findLockedPayment(paymentId);
        if (payment.getPaymentMethod() != PaymentMethod.ONLINE) {
            throw new BusinessException(HttpStatus.CONFLICT, "Payment is not an online checkout");
        }
        if (payment.getStatus() == PaymentStatus.CANCELLED || payment.getStatus() == PaymentStatus.FAILED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Payment attempt is no longer active");
        }
        payment.setProviderLinkId(checkoutLink.paymentLinkId());
        payment.setCheckoutUrl(checkoutLink.checkoutUrl());
        return toResponse(payment);
    }

    @Transactional
    public void processPayOsWebhook(
            long orderCode,
            int amount,
            String currency,
            String providerTransactionId,
            boolean successful) {
        Payment payment = findLockedPayment(orderCode);
        if (payment.getPaymentMethod() != PaymentMethod.ONLINE) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS order does not match an online payment");
        }
        if (!"VND".equalsIgnoreCase(currency)) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS payment currency must be VND");
        }
        if (BigDecimal.valueOf(amount).compareTo(payment.getAmount()) != 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "PayOS paid amount does not match the subscription");
        }
        if (!successful) {
            return;
        }
        if (payment.getStatus() == PaymentStatus.PAID) {
            if (payment.getProviderTransactionId() != null
                    && !Objects.equals(payment.getProviderTransactionId(), providerTransactionId)) {
                throw new BusinessException(HttpStatus.CONFLICT, "PayOS transaction reference does not match");
            }
            return;
        }
        if (payment.getStatus() == PaymentStatus.REFUNDED) {
            throw new BusinessException(HttpStatus.CONFLICT, "A refunded payment cannot be re-activated");
        }

        payment.setStatus(PaymentStatus.PAID);
        payment.setProviderTransactionId(providerTransactionId);
        payment.setPaidAt(clock.instant());
        paymentRepository.saveAndFlush(payment);
        invoiceService.issueForPaidPayment(payment);
        memberSubscriptionService.activateAfterSuccessfulPayment(payment.getSubscription().getId());
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsForMember(Long memberId) {
        findMember(memberId);
        return paymentRepository.findBySubscriptionMemberIdOrderByCreatedAtDesc(memberId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(Long actorId, Long paymentId) {
        User actor = findActiveUser(actorId);
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        authorizePaymentAccess(actor, payment);
        return toResponse(payment);
    }

    @Transactional(readOnly = true)
    public long getPayOsOrderCodeForCancellation(Long actorId, Long paymentId) {
        User actor = findActiveUser(actorId);
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        authorizePaymentAccess(actor, payment);
        if (payment.getPaymentMethod() != PaymentMethod.ONLINE || payment.getStatus() != PaymentStatus.PENDING) {
            throw new BusinessException(HttpStatus.CONFLICT, "Only pending PayOS payments can be cancelled");
        }
        return payment.getId();
    }

    @Transactional
    public PaymentResponse cancelPayOsPayment(Long actorId, Long paymentId) {
        User actor = findActiveUser(actorId);
        Payment payment = findLockedPayment(paymentId);
        authorizePaymentAccess(actor, payment);
        if (payment.getPaymentMethod() != PaymentMethod.ONLINE || payment.getStatus() != PaymentStatus.PENDING) {
            throw new BusinessException(HttpStatus.CONFLICT, "Only pending PayOS payments can be cancelled");
        }
        payment.setStatus(PaymentStatus.CANCELLED);
        payment.setCheckoutUrl(null);
        return toResponse(payment);
    }

    private Payment findIdempotentPayment(RecordPaymentRequest request, Long actorId) {
        String key = normalizeIdempotencyKey(request.idempotencyKey());
        if (key == null) {
            return null;
        }
        Payment existing = paymentRepository.findByIdempotencyKey(key).orElse(null);
        if (existing == null) {
            return null;
        }
        boolean matches = existing.getCreatedBy().getId().equals(actorId)
                && existing.getSubscription().getId().equals(request.subscriptionId())
                && existing.getPaymentMethod() == request.paymentMethod()
                && existing.getAmount().compareTo(request.amount()) == 0;
        if (!matches) {
            throw new BusinessException(HttpStatus.CONFLICT, "Idempotency key was already used for another payment");
        }
        return existing;
    }

    private MemberSubscription findLockedSubscription(Long subscriptionId) {
        return subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
    }

    private Payment findLockedPayment(Long paymentId) {
        return paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
    }

    private void ensurePendingSubscription(MemberSubscription subscription) {
        if (subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not awaiting payment");
        }
    }

    private void ensureExactAmount(BigDecimal requestedAmount, MemberSubscription subscription) {
        if (requestedAmount.compareTo(subscription.getPriceAtPurchase()) != 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "Payment amount must match the subscription price");
        }
    }

    private void ensureWholeVndAmount(BigDecimal amount) {
        try {
            int amountInVnd = amount.intValueExact();
            if (amountInVnd <= 0) {
                throw new ArithmeticException("Amount must be positive");
            }
        } catch (ArithmeticException exception) {
            throw new BadRequestException("PayOS requires a positive whole-number VND amount");
        }
    }

    private String normalizeIdempotencyKey(String key) {
        return key == null || key.isBlank() ? null : key.trim();
    }

    private User findActiveUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Account is not active");
        }
        return user;
    }

    private User findMember(Long memberId) {
        User member = findActiveUser(memberId);
        if (member.getRole() != UserRole.MEMBER) {
            throw new ResourceNotFoundException("Member", memberId);
        }
        return member;
    }

    private void authorizePaymentAccess(User actor, Payment payment) {
        if (actor.getRole() == UserRole.MEMBER) {
            if (!actor.getId().equals(payment.getSubscription().getMember().getId())) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "Members can only view their own payments");
            }
            return;
        }
        if (actor.getRole() != UserRole.RECEPTIONIST && actor.getRole() != UserRole.CENTER_MANAGER) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "You are not allowed to view this payment");
        }
    }

    private PaymentResponse toResponse(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getSubscription().getId(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getStatus(),
                payment.getCheckoutUrl(),
                payment.getPaidAt()
        );
    }
}
