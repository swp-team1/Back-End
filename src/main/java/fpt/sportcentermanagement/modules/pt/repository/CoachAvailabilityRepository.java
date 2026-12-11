package fpt.sportcentermanagement.modules.pt.repository;

import fpt.sportcentermanagement.modules.pt.entity.CoachAvailability;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface CoachAvailabilityRepository extends JpaRepository<CoachAvailability, Long> {

    @EntityGraph(attributePaths = {"coach"})
    Optional<CoachAvailability> findByIdAndDeletedAtIsNull(Long id);

    List<CoachAvailability> findByCoachIdAndAvailableDateAndDeletedAtIsNullOrderByStartTimeAsc(
            Long coachId, LocalDate availableDate
    );

    @Query("""
            select a from CoachAvailability a
            where a.deletedAt is null
              and (:coachId is null or a.coach.id = :coachId)
              and (:fromDate is null or a.availableDate >= :fromDate)
              and (:toDate is null or a.availableDate <= :toDate)
            order by a.availableDate asc, a.startTime asc
            """)
    List<CoachAvailability> search(
            @Param("coachId") Long coachId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query("""
            select distinct a.coach.id from CoachAvailability a
            where a.deletedAt is null
              and a.availableDate >= :today
              and a.coach.deletedAt is null
            """)
    List<Long> findCoachIdsOfferingFrom(@Param("today") LocalDate today);
}
