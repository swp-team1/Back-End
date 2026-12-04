package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ClassSessionRepository extends JpaRepository<ClassSession, Long> {

    List<ClassSession> findBySessionDateBetween(LocalDate startDate, LocalDate endDate);

    List<ClassSession> findByScheduleRuleId(Long scheduleRuleId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select classSession from ClassSession classSession "
            + "where classSession.id = :id and classSession.deletedAt is null")
    Optional<ClassSession> findByIdForUpdate(@Param("id") Long id);
}
