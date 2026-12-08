package fpt.sportcentermanagement.modules.invoice.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.invoice.dto.InvoiceResponse;
import fpt.sportcentermanagement.modules.invoice.service.InvoiceService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/invoices")
@Tag(name = "Invoices", description = "Member and staff invoice access and PDF export")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "List all center invoices with optional memberId filter (MANAGER/RECEPTIONIST)")
    public ResponseEntity<ApiResponse<List<InvoiceResponse>>> listAll(
            @RequestParam(required = false) Long memberId) {
        return ResponseEntity.ok(ApiResponse.success(invoiceService.listAll(memberId)));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "List the authenticated member's invoices")
    public ResponseEntity<ApiResponse<List<InvoiceResponse>>> listMyInvoices(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(invoiceService.listForMember(principal.getId())));
    }

    @GetMapping("/payments/{paymentId}")
    @PreAuthorize("hasAnyRole('MEMBER', 'MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Get invoice by payment id")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getForPayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long paymentId) {
        return ResponseEntity.ok(ApiResponse.success(
                invoiceService.getForPayment(principal.getId(), principal.getRole(), paymentId)
        ));
    }

    @GetMapping("/{invoiceId}/export")
    @PreAuthorize("hasAnyRole('MEMBER', 'MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Export an invoice as a PDF file")
    public ResponseEntity<byte[]> exportInvoicePdf(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long invoiceId) {
        InvoiceService.InvoiceExport export = invoiceService.exportPdfByInvoiceId(
                principal.getId(), principal.getRole(), invoiceId
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + export.invoiceNumber() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(export.pdfBytes());
    }

    @GetMapping("/payments/{paymentId}/export")
    @PreAuthorize("hasAnyRole('MEMBER', 'MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Export an invoice as a PDF file by payment id")
    public ResponseEntity<byte[]> exportInvoicePdfByPayment(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long paymentId) {
        InvoiceService.InvoiceExport export = invoiceService.exportPdfByPaymentId(
                principal.getId(), principal.getRole(), paymentId
        );
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + export.invoiceNumber() + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(export.pdfBytes());
    }
}
