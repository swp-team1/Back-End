package fpt.sportcentermanagement.modules.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSupportRequest(
        @NotBlank @Size(max = 200) String subject,
        @NotBlank @Size(max = 10000) String description,
        @Size(max = 50) String category,
        @Size(max = 20) String priority
) {
    public CreateSupportRequest(String subject, String description) {
        this(subject, description, null, null);
    }
}
