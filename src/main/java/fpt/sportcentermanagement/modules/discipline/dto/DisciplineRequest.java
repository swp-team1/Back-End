package fpt.sportcentermanagement.modules.discipline.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DisciplineRequest(
        @NotBlank(message = "Discipline name is required")
        @Size(max = 100, message = "Discipline name must not exceed 100 characters")
        String name,

        String description,
        Boolean isActive
) {
}
