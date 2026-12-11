package fpt.sportcentermanagement.modules.membership.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import fpt.sportcentermanagement.common.enums.PackageType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record MembershipPackageRequest(
        @NotBlank @Size(max = 120) String name,
        String description,
        @NotNull @DecimalMin("1") @DecimalMax("9999999999") BigDecimal price,
        @NotNull @Positive Integer durationDays,
        @Positive Integer sessionLimit,
        @NotNull Boolean isActive,
        PackageType packageType,
        Integer sessionDurationMinutes
) {
    @AssertTrue(message = "Price must be a whole-number VND amount")
    public boolean isPriceWholeVnd() {
        return price == null || price.stripTrailingZeros().scale() <= 0;
    }

    public MembershipPackageRequest(
            String name,
            String description,
            BigDecimal price,
            Integer durationDays,
            Integer sessionLimit,
            Boolean isActive) {
        this(name, description, price, durationDays, sessionLimit, isActive, null, null);
    }
}
