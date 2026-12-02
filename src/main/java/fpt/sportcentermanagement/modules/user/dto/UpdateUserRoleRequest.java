package fpt.sportcentermanagement.modules.user.dto;

import fpt.sportcentermanagement.common.enums.UserRole;
import jakarta.validation.constraints.NotNull;

public record UpdateUserRoleRequest(
        @NotNull(message = "Role is required")
        UserRole role
) {
}
