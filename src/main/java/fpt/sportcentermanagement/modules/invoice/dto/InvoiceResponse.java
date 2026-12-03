package fpt.sportcentermanagement.modules.invoice.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record InvoiceResponse(
        Long id,
        Long paymentId,
        String invoiceNumber,
        Long subscriptionId,
        Long memberId,
        BigDecimal totalAmount,
        Instant issuedAt
) {
}
