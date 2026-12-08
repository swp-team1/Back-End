package fpt.sportcentermanagement.modules.report.dto;

import java.math.BigDecimal;

public record PackageRevenueItem(
        Long packageId,
        String packageName,
        long transactionCount,
        BigDecimal revenue
) {
}
