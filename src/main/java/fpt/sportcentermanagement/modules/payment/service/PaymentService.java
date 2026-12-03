package fpt.sportcentermanagement.modules.payment.service;

import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.exception.BadRequestException;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.payment.dto.CancelPaymentRequest;
import fpt.sportcentermanagement.modules.payment.dto.PayOsWebhookAck;
import fpt.sportcentermanagement.modules.payment.dto.PayOsWebhookRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.RecordPaymentRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class PaymentService {

    private final PaymentTransactionService paymentTransactionService;
    private final PayOsGateway payOsGateway;

    public PaymentService(
            PaymentTransactionService paymentTransactionService,
            PayOsGateway payOsGateway) {
        this.paymentTransactionService = paymentTransactionService;
        this.payOsGateway = payOsGateway;
    }

    public PaymentResponse recordOfflinePayment(Long staffId, RecordPaymentRequest request) {
        return paymentTransactionService.recordOfflinePayment(staffId, request);
    }

    public PaymentResponse createOnlineCheckout(Long memberId, RecordPaymentRequest request) {
        PaymentResponse payment = paymentTransactionService.createOnlinePaymentIntent(memberId, request);
        if (payment.status() != PaymentStatus.PENDING || payment.checkoutUrl() != null) {
            return payment;
        }

        int amount;
        try {
            amount = payment.amount().intValueExact();
        } catch (ArithmeticException exception) {
            throw new BadRequestException("PayOS requires a whole-number VND amount");
        }
        if (payment.id() <= 0 || payment.id() > Integer.MAX_VALUE) {
            throw new BusinessException(HttpStatus.CONFLICT, "Payment id cannot be used as a PayOS orderCode");
        }
        return paymentTransactionService.attachPayOsCheckoutLink(
                payment.id(),
                payOsGateway.createPaymentLink(payment.id(), amount)
        );
    }

    public PayOsWebhookAck handlePayOsWebhook(PayOsWebhookRequest request) {
        if (!payOsGateway.verifyWebhookSignature(request.data(), request.signature())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid PayOS webhook signature");
        }
        long orderCode = readLong(request.data().get("orderCode"), "orderCode");
        int amount = readInteger(request.data().get("amount"), "amount");
        String currency = readString(request.data().get("currency"), "currency");
        String providerTransactionId = optionalString(request.data().get("reference"));
        boolean successful = Boolean.TRUE.equals(request.success())
                && "00".equals(request.code())
                && "00".equals(readString(request.data().get("code"), "code"));
        if (successful && (providerTransactionId == null || providerTransactionId.isBlank())) {
            throw new BadRequestException("PayOS success webhook must include its transaction reference");
        }
        paymentTransactionService.processPayOsWebhook(
                orderCode,
                amount,
                currency,
                providerTransactionId,
                successful
        );
        return PayOsWebhookAck.acknowledged();
    }

    public PaymentResponse cancelOnlinePayment(Long actorId, Long paymentId, CancelPaymentRequest request) {
        long orderCode = paymentTransactionService.getPayOsOrderCodeForCancellation(actorId, paymentId);
        payOsGateway.cancelPaymentLink(orderCode, request.reason());
        return paymentTransactionService.cancelPayOsPayment(actorId, paymentId);
    }

    public List<PaymentResponse> getPaymentsForMember(Long memberId) {
        return paymentTransactionService.getPaymentsForMember(memberId);
    }

    public PaymentResponse getPayment(Long actorId, Long paymentId) {
        return paymentTransactionService.getPayment(actorId, paymentId);
    }

    private long readLong(Object value, String field) {
        if (value == null) {
            throw new BadRequestException("PayOS webhook is missing " + field);
        }
        try {
            return new BigDecimal(value.toString()).longValueExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new BadRequestException("PayOS webhook has an invalid " + field);
        }
    }

    private int readInteger(Object value, String field) {
        if (value == null) {
            throw new BadRequestException("PayOS webhook is missing " + field);
        }
        try {
            return new BigDecimal(value.toString()).intValueExact();
        } catch (NumberFormatException | ArithmeticException exception) {
            throw new BadRequestException("PayOS webhook has an invalid " + field);
        }
    }

    private String readString(Object value, String field) {
        String result = optionalString(value);
        if (result == null || result.isBlank()) {
            throw new BadRequestException("PayOS webhook is missing " + field);
        }
        return result;
    }

    private String optionalString(Object value) {
        return value == null ? null : value.toString();
    }
}
