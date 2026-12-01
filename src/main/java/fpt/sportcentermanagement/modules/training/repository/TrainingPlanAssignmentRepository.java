package fpt.sportcentermanagement.modules.training.repository;

import fpt.sportcentermanagement.modules.training.entity.TrainingPlanAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrainingPlanAssignmentRepository extends JpaRepository<TrainingPlanAssignment, Long> {

    List<TrainingPlanAssignment> findByTrainingPlanId(Long trainingPlanId);
}
