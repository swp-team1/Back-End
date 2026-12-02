package fpt.sportcentermanagement.modules.user.dto;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.user.entity.User;

import java.time.Instant;

/**
 * Safe public/summary projection of a User without sensitive credential fields.
 */
public record UserSummaryResponse(
        Long id,
        String email,
        String fullName,
        String phone,
        UserRole role,
        AccountStatus accountStatus,
        Instant lastLoginAt
) {
    public static UserSummaryResponse from(User user) {
        return new UserSummaryResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getRole(),
                user.getAccountStatus(),
                user.getLastLoginAt()
        );
    }
}
