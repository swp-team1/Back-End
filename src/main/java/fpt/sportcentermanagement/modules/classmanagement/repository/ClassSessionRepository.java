package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ClassSessionRepository extends JpaRepository<ClassSession, Long> {

    List<ClassSession> findBySessionDateBetween(LocalDate startDate, LocalDate endDate);

    List<ClassSession> findByScheduleRuleId(Long scheduleRuleId);

    List<ClassSession> findBySessionDateBetweenOrderBySessionDateAscStartTimeAsc(
            LocalDate startDate,
            LocalDate endDate
    );

    List<ClassSession> findByCoachIdAndSessionDateBetweenOrderBySessionDateAscStartTimeAsc(
            Long coachId,
            LocalDate startDate,
            LocalDate endDate
    );

    List<ClassSession> findBySessionDateOrderByStartTimeAsc(LocalDate sessionDate);

    boolean existsByScheduleRuleIdAndSessionDate(Long scheduleRuleId, LocalDate sessionDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from ClassSession session where session.id = :id")
    Optional<ClassSession> findByIdForUpdate(@Param("id") Long id);

}
