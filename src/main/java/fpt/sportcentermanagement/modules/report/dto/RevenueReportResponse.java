package fpt.sportcentermanagement.modules.report.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record RevenueReportResponse(
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal totalRevenue,
        Long paidPaymentCount,
        Long activeMemberCount,
        Long confirmedBookingCount
) {
}
