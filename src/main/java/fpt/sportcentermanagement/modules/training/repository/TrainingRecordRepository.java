package fpt.sportcentermanagement.modules.training.repository;

import fpt.sportcentermanagement.modules.training.entity.TrainingRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TrainingRecordRepository extends JpaRepository<TrainingRecord, Long> {

    List<TrainingRecord> findByMemberId(Long memberId);

    List<TrainingRecord> findByMemberIdOrderByUpdatedAtDesc(Long memberId);

    List<TrainingRecord> findByCoachIdOrderByUpdatedAtDesc(Long coachId);
}
