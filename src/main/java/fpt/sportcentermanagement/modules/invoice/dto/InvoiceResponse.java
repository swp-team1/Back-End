package fpt.sportcentermanagement.modules.invoice.dto;

import fpt.sportcentermanagement.modules.invoice.entity.Invoice;

import java.math.BigDecimal;
import java.time.Instant;

public record InvoiceResponse(
        Long id,
        Long paymentId,
        Long subscriptionId,
        String invoiceNumber,
        BigDecimal totalAmount,
        Instant issuedAt
) {
    public static InvoiceResponse from(Invoice invoice) {
        return new InvoiceResponse(
                invoice.getId(),
                invoice.getPayment().getId(),
                invoice.getPayment().getSubscription().getId(),
                invoice.getInvoiceNumber(),
                invoice.getTotalAmount(),
                invoice.getIssuedAt()
        );
    }
}
