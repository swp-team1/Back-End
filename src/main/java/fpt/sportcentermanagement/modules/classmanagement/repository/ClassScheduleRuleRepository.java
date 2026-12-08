package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
