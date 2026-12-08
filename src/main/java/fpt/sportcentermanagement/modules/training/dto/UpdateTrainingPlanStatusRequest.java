package fpt.sportcentermanagement.modules.training.dto;

import fpt.sportcentermanagement.common.enums.TrainingPlanStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateTrainingPlanStatusRequest(@NotNull TrainingPlanStatus status) {
}
