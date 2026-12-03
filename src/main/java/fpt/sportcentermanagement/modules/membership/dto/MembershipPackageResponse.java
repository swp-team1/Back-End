package fpt.sportcentermanagement.modules.membership.dto;

import java.math.BigDecimal;

public record MembershipPackageResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        Integer durationDays,
        Integer sessionLimit,
        Boolean isActive
) {
}
