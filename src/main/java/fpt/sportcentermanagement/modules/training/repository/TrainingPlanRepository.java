package fpt.sportcentermanagement.modules.training.repository;

import fpt.sportcentermanagement.modules.training.entity.TrainingPlan;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.TrainingPlanStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TrainingPlanRepository extends JpaRepository<TrainingPlan, Long> {

    List<TrainingPlan> findByCoachId(Long coachId);

    List<TrainingPlan> findByMemberId(Long memberId);

    List<TrainingPlan> findByCoachIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long coachId);

    @Query("""
            select distinct plan from TrainingPlan plan
            where plan.deletedAt is null
              and plan.status in :statuses
              and (plan.member.id = :memberId or exists (
                  select booking.id from ClassBooking booking
                  where booking.classSession.sportClass.id = plan.sportClass.id
                    and booking.member.id = :memberId
                    and booking.status = :bookingStatus
                    and booking.deletedAt is null
                    and booking.classSession.deletedAt is null
              ))
            order by plan.createdAt desc
            """)
    List<TrainingPlan> findVisibleToMember(
            @Param("memberId") Long memberId,
            @Param("statuses") List<TrainingPlanStatus> statuses,
            @Param("bookingStatus") BookingStatus bookingStatus
    );

    Optional<TrainingPlan> findByIdAndCoachIdAndDeletedAtIsNull(Long id, Long coachId);
}
