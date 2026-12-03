package fpt.sportcentermanagement.modules.user.dto;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;

public record UserResponse(
        Long id,
        String email,
        String fullName,
        String phone,
        UserRole role,
        AccountStatus accountStatus
) {
}
