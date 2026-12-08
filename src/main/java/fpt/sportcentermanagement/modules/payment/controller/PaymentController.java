package fpt.sportcentermanagement.modules.payment.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.payment.dto.CreateOnlineCheckoutRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.PayosWebhookRequest;
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.dto.VnpayIpnResponse;
import fpt.sportcentermanagement.modules.payment.service.PaymentService;
import fpt.sportcentermanagement.modules.payment.service.VnpayPaymentService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Offline, PayOS, and VNPAY Sandbox subscription payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final VnpayPaymentService vnpayPaymentService;

    public PaymentController(PaymentService paymentService, VnpayPaymentService vnpayPaymentService) {
        this.paymentService = paymentService;
        this.vnpayPaymentService = vnpayPaymentService;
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

    @PostMapping("/vnpay/checkout")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Create or replay an idempotent VNPAY Sandbox checkout URL")
    public ResponseEntity<ApiResponse<PaymentResponse>> createVnpayCheckout(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateOnlineCheckoutRequest request,
            HttpServletRequest httpRequest) {
        String clientIp = extractClientIp(httpRequest);
        PaymentResponse payment = vnpayPaymentService.createCheckout(principal.getId(), request, clientIp);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("VNPAY checkout created successfully", payment));
    }

    @GetMapping("/vnpay/ipn")
    @Operation(summary = "VNPAY Server-to-Server IPN callback")
    public ResponseEntity<VnpayIpnResponse> vnpayIpn(@RequestParam Map<String, String> params) {
        return ResponseEntity.ok(vnpayPaymentService.processIpn(params));
    }

    @GetMapping("/vnpay/return")
    @Operation(summary = "VNPAY browser return callback")
    public ResponseEntity<ApiResponse<PaymentResponse>> vnpayReturn(@RequestParam Map<String, String> params) {
        return ResponseEntity.ok(ApiResponse.success(
                "VNPAY callback processed",
                vnpayPaymentService.processReturn(params)
        ));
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

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
