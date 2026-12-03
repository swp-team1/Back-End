package fpt.sportcentermanagement.modules.invoice.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.invoice.dto.InvoiceResponse;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<InvoiceResponse>> getMyInvoices(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(invoiceService.getInvoicesForMember(Long.valueOf(jwt.getSubject())));
    }

    @GetMapping("/{invoiceId}")
    @PreAuthorize("hasAnyRole('MEMBER', 'RECEPTIONIST', 'CENTER_MANAGER')")
    public ApiResponse<InvoiceResponse> getInvoice(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long invoiceId) {
        return ApiResponse.success(invoiceService.getInvoice(Long.valueOf(jwt.getSubject()), invoiceId));
    }

    @GetMapping("/payments/{paymentId}")
    @PreAuthorize("hasAnyRole('MEMBER', 'RECEPTIONIST', 'CENTER_MANAGER')")
    public ApiResponse<InvoiceResponse> getInvoiceByPayment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long paymentId) {
        return ApiResponse.success(invoiceService.getInvoiceByPayment(
                Long.valueOf(jwt.getSubject()),
                paymentId
        ));
    }
}
