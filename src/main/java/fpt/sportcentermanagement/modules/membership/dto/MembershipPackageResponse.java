package fpt.sportcentermanagement.modules.membership.dto;

import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;

import java.math.BigDecimal;

public record MembershipPackageResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        Integer durationDays,
        Integer sessionLimit,
        Boolean isActive,
        PackageType packageType,
        Integer sessionDurationMinutes
) {
    public static MembershipPackageResponse from(MembershipPackage membershipPackage) {
        return new MembershipPackageResponse(
                membershipPackage.getId(),
                membershipPackage.getName(),
                membershipPackage.getDescription(),
                membershipPackage.getPrice(),
                membershipPackage.getDurationDays(),
                membershipPackage.getSessionLimit(),
                membershipPackage.getIsActive(),
                membershipPackage.getPackageType(),
                membershipPackage.getSessionDurationMinutes()
        );
    }
}
