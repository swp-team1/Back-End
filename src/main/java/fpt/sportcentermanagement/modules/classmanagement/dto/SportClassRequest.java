package fpt.sportcentermanagement.modules.classmanagement.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SportClassRequest(
        @NotBlank(message = "Class name is required")
        @Size(max = 150, message = "Class name must not exceed 150 characters")
        String name,

        String description,

        @NotNull(message = "Discipline ID is required")
        Long disciplineId,

        @NotNull(message = "Max capacity is required")
        @Min(value = 1, message = "Max capacity must be at least 1")
        Integer maxCapacity,

        Boolean isActive
) {
}
