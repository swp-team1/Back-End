package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ClassSessionRepository extends JpaRepository<ClassSession, Long> {

    List<ClassSession> findBySessionDateBetween(LocalDate startDate, LocalDate endDate);

    List<ClassSession> findByScheduleRuleId(Long scheduleRuleId);
}
