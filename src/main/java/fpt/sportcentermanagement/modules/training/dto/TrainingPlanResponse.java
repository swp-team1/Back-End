package fpt.sportcentermanagement.modules.training.dto;

import fpt.sportcentermanagement.common.enums.TrainingPlanStatus;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlan;

import java.time.LocalDate;

public record TrainingPlanResponse(
        Long id,
        Long coachId,
        Long memberId,
        Long sportClassId,
        String title,
        String description,
        String goal,
        LocalDate startDate,
        LocalDate endDate,
        TrainingPlanStatus status
) {
    public static TrainingPlanResponse from(TrainingPlan plan) {
        return new TrainingPlanResponse(
                plan.getId(),
                plan.getCoach().getId(),
                plan.getMember() == null ? null : plan.getMember().getId(),
                plan.getSportClass() == null ? null : plan.getSportClass().getId(),
                plan.getTitle(),
                plan.getDescription(),
                plan.getGoal(),
                plan.getStartDate(),
                plan.getEndDate(),
                plan.getStatus()
        );
    }
}
