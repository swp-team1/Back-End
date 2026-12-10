package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ClassScheduleRuleRepository extends JpaRepository<ClassScheduleRule, Long> {

    List<ClassScheduleRule> findBySportClassIdAndIsActiveTrue(Long sportClassId);

    @EntityGraph(attributePaths = {"sportClass", "coach", "room"})
    List<ClassScheduleRule> findByDeletedAtIsNullOrderByIdDesc();

    @EntityGraph(attributePaths = {"sportClass", "coach", "room"})
    List<ClassScheduleRule> findBySportClassIdAndDeletedAtIsNullOrderByIdDesc(Long sportClassId);

    @EntityGraph(attributePaths = {"sportClass", "coach", "room"})
    Optional<ClassScheduleRule> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select rule from ClassScheduleRule rule where rule.id = :id and rule.deletedAt is null")
    Optional<ClassScheduleRule> findByIdForUpdateAndDeletedAtIsNull(@Param("id") Long id);
}
