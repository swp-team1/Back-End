package fpt.sportcentermanagement.modules.subscription.dto;

import fpt.sportcentermanagement.common.enums.SubscriptionStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MemberSubscriptionResponse(
        Long id,
        Long memberId,
        Long membershipPackageId,
        SubscriptionStatus status,
        LocalDate startDate,
        LocalDate endDate,
        Integer remainingSessions,
        BigDecimal priceAtPurchase
) {
}
