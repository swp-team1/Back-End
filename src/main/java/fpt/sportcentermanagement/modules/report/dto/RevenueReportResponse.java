package fpt.sportcentermanagement.modules.report.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RevenueReportResponse(
        LocalDate startDate,
        LocalDate endDate,
        String currency,
        BigDecimal paidRevenue,
        long paidTransactions,
        long activeMembers,
        long confirmedBookings
) {
}
