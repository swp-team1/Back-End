package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClassScheduleRuleRepository extends JpaRepository<ClassScheduleRule, Long> {

    List<ClassScheduleRule> findBySportClassIdAndIsActiveTrue(Long sportClassId);

    List<ClassScheduleRule> findByIsActiveTrue();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select rule from ClassScheduleRule rule where rule.id = :id")
    Optional<ClassScheduleRule> findByIdForUpdate(@Param("id") Long id);
}
