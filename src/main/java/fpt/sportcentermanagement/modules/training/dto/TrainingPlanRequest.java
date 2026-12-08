package fpt.sportcentermanagement.modules.training.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record TrainingPlanRequest(
        Long memberId,
        Long sportClassId,
        @NotBlank @Size(max = 200) String title,
        String description,
        @Size(max = 255) String goal,
        LocalDate startDate,
        LocalDate endDate
) {
}
