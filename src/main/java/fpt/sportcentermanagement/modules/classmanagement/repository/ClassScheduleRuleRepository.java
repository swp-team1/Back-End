package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassScheduleRuleRepository extends JpaRepository<ClassScheduleRule, Long> {

    List<ClassScheduleRule> findBySportClassIdAndIsActiveTrue(Long sportClassId);
}
