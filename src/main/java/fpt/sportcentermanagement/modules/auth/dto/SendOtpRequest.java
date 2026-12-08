package fpt.sportcentermanagement.modules.auth.dto;

import fpt.sportcentermanagement.common.enums.OtpPurpose;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record SendOtpRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        String email,

        OtpPurpose purpose
) {
}
