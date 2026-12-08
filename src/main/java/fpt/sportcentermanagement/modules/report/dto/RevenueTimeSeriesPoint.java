package fpt.sportcentermanagement.modules.report.dto;

import java.math.BigDecimal;

public record RevenueTimeSeriesPoint(
        String period,
        BigDecimal revenue,
        long transactionCount
) {
}
