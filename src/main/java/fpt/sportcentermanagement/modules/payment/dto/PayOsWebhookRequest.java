package fpt.sportcentermanagement.modules.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record PayOsWebhookRequest(
        @NotBlank String code,
        String desc,
        @NotNull Boolean success,
        @NotNull Map<String, Object> data,
        @NotBlank String signature
) {
}
