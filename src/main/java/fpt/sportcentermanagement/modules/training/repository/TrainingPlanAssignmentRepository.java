package fpt.sportcentermanagement.modules.training.repository;

import fpt.sportcentermanagement.modules.training.entity.TrainingPlanAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TrainingPlanAssignmentRepository extends JpaRepository<TrainingPlanAssignment, Long> {

    List<TrainingPlanAssignment> findByTrainingPlanId(Long trainingPlanId);

    List<TrainingPlanAssignment> findByMemberIdOrderByDueDateAsc(Long memberId);

    Optional<TrainingPlanAssignment> findByIdAndMemberId(Long id, Long memberId);

    Optional<TrainingPlanAssignment> findByIdAndTrainingPlanCoachId(Long id, Long coachId);
}
