package fpt.sportcentermanagement.modules.facility.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record RoomRequest(
        @NotBlank @Size(max = 100) String name,
        String description,
        @NotNull @Positive Integer capacity,
        @NotNull Boolean isActive
) {
}
