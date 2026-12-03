package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SportClassRepository extends JpaRepository<SportClass, Long> {

    List<SportClass> findByDisciplineIdAndIsActiveTrue(Long disciplineId);

    List<SportClass> findByIsActiveTrue();

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
