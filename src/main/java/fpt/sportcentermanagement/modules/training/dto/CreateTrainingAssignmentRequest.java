package fpt.sportcentermanagement.modules.training.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record CreateTrainingAssignmentRequest(
        Long memberId,
        @NotBlank @Size(max = 200) String title,
        String description,
        LocalDate dueDate
) {
}
