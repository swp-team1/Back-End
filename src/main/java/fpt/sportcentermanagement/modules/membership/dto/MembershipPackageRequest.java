package fpt.sportcentermanagement.modules.membership.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record MembershipPackageRequest(
        @NotBlank @Size(max = 120) String name,
        String description,
        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal price,
        @NotNull @Positive Integer durationDays,
        @Positive Integer sessionLimit,
        @NotNull Boolean isActive
) {
}
