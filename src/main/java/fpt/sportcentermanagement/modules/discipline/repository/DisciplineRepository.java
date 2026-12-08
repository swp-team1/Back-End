package fpt.sportcentermanagement.modules.discipline.repository;

import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DisciplineRepository extends JpaRepository<Discipline, Long> {

    List<Discipline> findByIsActiveTrue();

    List<Discipline> findByDeletedAtIsNullOrderByNameAsc();

    List<Discipline> findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    Optional<Discipline> findByIdAndDeletedAtIsNull(Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
