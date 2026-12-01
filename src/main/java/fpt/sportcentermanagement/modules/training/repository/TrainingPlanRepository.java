package fpt.sportcentermanagement.modules.training.repository;

import fpt.sportcentermanagement.modules.training.entity.TrainingPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrainingPlanRepository extends JpaRepository<TrainingPlan, Long> {

    List<TrainingPlan> findByCoachId(Long coachId);

    List<TrainingPlan> findByMemberId(Long memberId);
}
