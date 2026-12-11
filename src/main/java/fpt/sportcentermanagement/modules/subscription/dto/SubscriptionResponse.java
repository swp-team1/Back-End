package fpt.sportcentermanagement.modules.subscription.dto;

import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SubscriptionResponse(
        Long id,
        Long membershipPackageId,
        String membershipPackageName,
        SubscriptionStatus status,
        BigDecimal price,
        LocalDate startDate,
        LocalDate endDate,
        Integer remainingSessions,
        PackageType packageType,
        Integer sessionDurationMinutes
) {
    public static SubscriptionResponse from(MemberSubscription subscription) {
        return new SubscriptionResponse(
                subscription.getId(),
                subscription.getMembershipPackage().getId(),
                subscription.getMembershipPackage().getName(),
                subscription.getStatus(),
                subscription.getPriceAtPurchase(),
                subscription.getStartDate(),
                subscription.getEndDate(),
                subscription.getRemainingSessions(),
                subscription.getPackageTypeAtPurchase(),
                subscription.getSessionDurationMinutesAtPurchase()
        );
    }
}
