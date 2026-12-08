package fpt.sportcentermanagement.modules.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AIChatRequest(
        Long conversationId,
        @NotBlank @Size(max = 4000) String message
) {
}
