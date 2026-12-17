package fpt.sportcentermanagement.modules.payment.controller;

import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.common.response.PagedResponse;
import fpt.sportcentermanagement.modules.payment.dto.CancelPaymentRequest;
import fpt.sportcentermanagement.modules.payment.dto.CreateOnlineCheckoutRequest;
import fpt.sportcentermanagement.modules.payment.dto.PaymentResponse;
import fpt.sportcentermanagement.modules.payment.dto.SePayWebhookRequest;
import fpt.sportcentermanagement.modules.payment.dto.RecordOfflinePaymentRequest;
import fpt.sportcentermanagement.modules.payment.service.PaymentService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Cash, bank transfer, SePay, payment history, and export")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "List all center payments with filters and pagination (MANAGER/RECEPTIONIST)")
    public ResponseEntity<ApiResponse<PagedResponse<PaymentResponse>>> listAllPayments(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) PaymentMethod method,
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant through,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                paymentService.listAll(status, method, memberId, from, through, pageable)
        ));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Export filtered center payments to Excel (.xlsx) (MANAGER/RECEPTIONIST)")
    public ResponseEntity<byte[]> exportPaymentsExcel(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) PaymentMethod method,
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant through) {
        byte[] bytes = paymentService.exportPaymentsExcel(status, method, memberId, from, through);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"payments.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                ))
                .body(bytes);
    }

    @PostMapping("/online/checkout")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Create or replay an idempotent SePay QR checkout")
    public ResponseEntity<ApiResponse<PaymentResponse>> createOnlineCheckout(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateOnlineCheckoutRequest request) {
        PaymentResponse payment = paymentService.createOnlineCheckout(principal.getId(), request);
        if ((payment.status() == PaymentStatus.PENDING
                || payment.status() == PaymentStatus.RECONCILIATION_REQUIRED)
                && payment.checkoutUrl() == null) {
            return ResponseEntity.accepted()
                    .body(ApiResponse.accepted(
                            "Checkout status is unresolved; do not pay again or offline until reconciliation",
                            payment
                    ));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Checkout created successfully", payment));
    }

    @PostMapping("/offline")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    @Operation(summary = "Record an idempotent cash or bank-transfer payment (RECEPTIONIST only)")
    public ResponseEntity<ApiResponse<PaymentResponse>> recordOfflinePayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody RecordOfflinePaymentRequest request) {
        PaymentResponse payment = paymentService.recordOfflinePayment(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Payment recorded successfully", payment));
    }

    @PostMapping("/sepay/webhook")
    @Operation(summary = "Verify and process a SePay payment webhook")
    public ResponseEntity<Map<String, Object>> sepayWebhook(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody SePayWebhookRequest request) {
        paymentService.processSepayWebhook(request, authorization);
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/{paymentId}/cancel")
    @PreAuthorize("hasAnyRole('MEMBER', 'MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Cancel a PENDING payment")
    public ResponseEntity<ApiResponse<PaymentResponse>> cancelPendingPayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long paymentId,
            @Valid @RequestBody(required = false) CancelPaymentRequest request) {
        String reason = request != null ? request.reason() : null;
        PaymentResponse payment = paymentService.cancelPendingPayment(
                principal.getId(),
                principal.getRole(),
                paymentId,
                reason
        );
        return ResponseEntity.ok(ApiResponse.success(
                payment.status() == PaymentStatus.RECONCILIATION_REQUIRED
                        ? "Payment requires reconciliation"
                        : "Payment cancelled",
                payment
        ));
    }

    @PostMapping("/expire-pending")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Manually trigger expiration of stale PENDING payments")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> expirePendingPayments() {
        int expired = paymentService.expirePendingPayments();
        return ResponseEntity.ok(ApiResponse.success(Map.of("expired", expired)));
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
