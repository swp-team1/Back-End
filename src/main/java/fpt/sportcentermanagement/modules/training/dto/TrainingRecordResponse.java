package fpt.sportcentermanagement.modules.training.dto;

import fpt.sportcentermanagement.modules.training.entity.TrainingRecord;

public record TrainingRecordResponse(
        Long id,
        Long trainingPlanId,
        Long memberId,
        Long coachId,
        Long classSessionId,
        String result,
        String coachComment,
        String progressNote
) {
    public static TrainingRecordResponse from(TrainingRecord record) {
        return new TrainingRecordResponse(
                record.getId(),
                record.getTrainingPlan().getId(),
                record.getMember().getId(),
                record.getCoach().getId(),
                record.getClassSession() == null ? null : record.getClassSession().getId(),
                record.getResult(),
                record.getCoachComment(),
                record.getProgressNote()
        );
    }
}
