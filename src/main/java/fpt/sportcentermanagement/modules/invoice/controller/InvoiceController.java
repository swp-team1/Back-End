package fpt.sportcentermanagement.modules.invoice.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.invoice.dto.InvoiceResponse;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/invoices")
@Tag(name = "Invoices", description = "Member invoice and receipt access")
@PreAuthorize("hasRole('MEMBER')")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<InvoiceResponse>>> listMyInvoices(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(invoiceService.listForMember(principal.getId())));
    }

    @GetMapping("/payments/{paymentId}")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getForPayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long paymentId) {
        return ResponseEntity.ok(ApiResponse.success(
                invoiceService.getForPayment(principal.getId(), paymentId)
        ));
    }
}
