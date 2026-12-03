package fpt.sportcentermanagement.modules.payment.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.payment.dto.CancelPaymentRequest;
import fpt.sportcentermanagement.modules.payment.dto.PayOsWebhookAck;
import fpt.sportcentermanagement.modules.payment.dto.PayOsWebhookRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.RecordPaymentRequest;
import fpt.sportcentermanagement.modules.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/offline")
    @PreAuthorize("hasAnyRole('RECEPTIONIST', 'CENTER_MANAGER')")
    public ResponseEntity<ApiResponse<PaymentResponse>> recordOfflinePayment(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody RecordPaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                paymentService.recordOfflinePayment(Long.valueOf(jwt.getSubject()), request)
        ));
    }

    @PostMapping("/online/checkout")
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<PaymentResponse>> createOnlineCheckout(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody RecordPaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                paymentService.createOnlineCheckout(Long.valueOf(jwt.getSubject()), request)
        ));
    }

    @PostMapping("/payos/webhook")
    public ResponseEntity<PayOsWebhookAck> handlePayOsWebhook(
            @Valid @RequestBody PayOsWebhookRequest request) {
        return ResponseEntity.ok(paymentService.handlePayOsWebhook(request));
    }

    @PostMapping("/{paymentId}/cancel")
    @PreAuthorize("hasAnyRole('MEMBER', 'RECEPTIONIST', 'CENTER_MANAGER')")
    public ApiResponse<PaymentResponse> cancelOnlinePayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long paymentId,
            @Valid @RequestBody CancelPaymentRequest request) {
        return ApiResponse.success(paymentService.cancelOnlinePayment(
                Long.valueOf(jwt.getSubject()),
                paymentId,
                request
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<PaymentResponse>> getMyPayments(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(paymentService.getPaymentsForMember(Long.valueOf(jwt.getSubject())));
    }

    @GetMapping("/{paymentId}")
    @PreAuthorize("hasAnyRole('MEMBER', 'RECEPTIONIST', 'CENTER_MANAGER')")
    public ApiResponse<PaymentResponse> getPayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long paymentId) {
        return ApiResponse.success(paymentService.getPayment(Long.valueOf(jwt.getSubject()), paymentId));
    }
}
