package fpt.sportcentermanagement.modules.discipline.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DisciplineRequest(
        @NotBlank @Size(max = 100) String name,
        String description,
        @NotNull Boolean isActive
) {
}
