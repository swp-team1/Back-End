package fpt.sportcentermanagement.modules.report.dto;

import fpt.sportcentermanagement.common.enums.PaymentMethod;

import java.math.BigDecimal;

public record PaymentMethodRevenueItem(
        PaymentMethod paymentMethod,
        long transactionCount,
        BigDecimal revenue
) {
}
