package fpt.sportcentermanagement.modules.auth.dto;

import fpt.sportcentermanagement.modules.user.dto.UserSummaryResponse;

public record AuthResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresInSeconds,
        UserSummaryResponse user
) {
}
