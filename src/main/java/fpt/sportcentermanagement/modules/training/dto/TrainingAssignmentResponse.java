package fpt.sportcentermanagement.modules.training.dto;

import fpt.sportcentermanagement.common.enums.TrainingAssignmentStatus;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlanAssignment;

import java.time.Instant;
import java.time.LocalDate;

public record TrainingAssignmentResponse(
        Long id,
        Long trainingPlanId,
        Long memberId,
        String title,
        String description,
        LocalDate dueDate,
        TrainingAssignmentStatus status,
        Instant completedAt
) {
    public static TrainingAssignmentResponse from(TrainingPlanAssignment assignment) {
        return new TrainingAssignmentResponse(
                assignment.getId(),
                assignment.getTrainingPlan().getId(),
                assignment.getMember().getId(),
                assignment.getTitle(),
                assignment.getDescription(),
                assignment.getDueDate(),
                assignment.getStatus(),
                assignment.getCompletedAt()
        );
    }
}
