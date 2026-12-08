package fpt.sportcentermanagement.modules.payment.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.payment.dto.CreateOnlineCheckoutRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.PayosWebhookRequest;
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.service.PaymentService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Offline and PayOS subscription payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/online/checkout")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Create or replay an idempotent PayOS checkout")
    public ResponseEntity<ApiResponse<PaymentResponse>> createOnlineCheckout(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateOnlineCheckoutRequest request) {
        PaymentResponse payment = paymentService.createOnlineCheckout(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Checkout created successfully", payment));
    }

    @PostMapping("/offline")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Record an idempotent cash or bank-transfer payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> recordOfflinePayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RecordOfflinePaymentRequest request) {
        PaymentResponse payment = paymentService.recordOfflinePayment(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Payment recorded successfully", payment));
    }

    @PostMapping("/payos/webhook")
    @Operation(summary = "Verify and process a PayOS payment webhook")
    public ResponseEntity<Map<String, String>> payosWebhook(@RequestBody PayosWebhookRequest request) {
        paymentService.processPayosWebhook(request);
        return ResponseEntity.ok(Map.of("code", "00", "desc", "success"));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> listMyPayments(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.listForMember(principal.getId())));
    }

    @GetMapping("/{paymentId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long paymentId) {
        return ResponseEntity.ok(ApiResponse.success(
                paymentService.getPayment(principal.getId(), principal.getRole(), paymentId)
        ));
    }
}
