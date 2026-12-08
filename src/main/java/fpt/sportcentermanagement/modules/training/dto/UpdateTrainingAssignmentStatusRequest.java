package fpt.sportcentermanagement.modules.training.dto;

import fpt.sportcentermanagement.common.enums.TrainingAssignmentStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateTrainingAssignmentStatusRequest(@NotNull TrainingAssignmentStatus status) {
}
