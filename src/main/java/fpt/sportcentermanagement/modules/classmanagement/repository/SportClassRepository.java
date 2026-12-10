package fpt.sportcentermanagement.modules.classmanagement.repository;

import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SportClassRepository extends JpaRepository<SportClass, Long> {

    List<SportClass> findByDisciplineIdAndIsActiveTrue(Long disciplineId);

    @EntityGraph(attributePaths = {"discipline"})
    List<SportClass> findByDeletedAtIsNullOrderByNameAsc();

    @EntityGraph(attributePaths = {"discipline"})
    List<SportClass> findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    @EntityGraph(attributePaths = {"discipline"})
    List<SportClass> findByDisciplineIdAndDeletedAtIsNullOrderByNameAsc(Long disciplineId);

    @EntityGraph(attributePaths = {"discipline"})
    List<SportClass> findByDisciplineIdAndIsActiveTrueAndDeletedAtIsNullOrderByNameAsc(Long disciplineId);

    @EntityGraph(attributePaths = {"discipline"})
    Optional<SportClass> findByIdAndDeletedAtIsNull(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select sportClass from SportClass sportClass where sportClass.id = :id and sportClass.deletedAt is null")
    Optional<SportClass> findByIdForUpdateAndDeletedAtIsNull(@Param("id") Long id);
}
