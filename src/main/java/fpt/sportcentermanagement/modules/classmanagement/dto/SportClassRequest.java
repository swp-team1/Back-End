package fpt.sportcentermanagement.modules.classmanagement.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SportClassRequest(
        @NotBlank @Size(max = 150) String name,
        String description,
        @NotNull @Positive Long disciplineId,
        @NotNull @Positive Integer maxCapacity,
        @NotNull Boolean isActive
) {
}
