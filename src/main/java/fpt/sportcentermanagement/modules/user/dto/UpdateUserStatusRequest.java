package fpt.sportcentermanagement.modules.user.dto;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusRequest(
        @NotNull(message = "Account status is required")
        AccountStatus accountStatus
) {
}
