package fpt.sportcentermanagement.modules.auth.dto;

import fpt.sportcentermanagement.common.enums.OtpPurpose;

import java.time.Instant;

public record VerifyOtpResponse(
        String email,
        OtpPurpose purpose,
        boolean verified,
        Instant verifiedAt
) {
}
