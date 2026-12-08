package fpt.sportcentermanagement.modules.training.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateTrainingRecordRequest(
        @NotNull @Positive Long memberId,
        Long classSessionId,
        String result,
        String coachComment,
        String progressNote
) {
}
