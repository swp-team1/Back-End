package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.payment.dto.CreateOnlineCheckoutRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.PayosWebhookRequest;
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionService transactionService;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentTransactionService transactionService) {
        this.paymentRepository = paymentRepository;
        this.transactionService = transactionService;
    }

    public PaymentResponse createOnlineCheckout(Long memberId, CreateOnlineCheckoutRequest request) {
        PaymentTransactionService.OnlineCheckoutResult result;
        try {
            result = transactionService.createOnlineCheckout(memberId, request);
        } catch (DataIntegrityViolationException ex) {
            result = transactionService.createOnlineCheckout(memberId, request);
        }
        if (!result.checkoutReady()) {
            throw new BusinessException(
                    HttpStatus.BAD_GATEWAY,
                    "PayOS checkout could not be confirmed; retry with the same idempotencyKey"
            );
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
    public PaymentResponse getPayment(Long actorId, UserRole role, Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", paymentId));
        if (!isStaff(role) && !payment.getSubscription().getMember().getId().equals(actorId)) {
            throw new ResourceNotFoundException("Payment", paymentId);
        }
        return PaymentResponse.from(payment);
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
