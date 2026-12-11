package fpt.sportcentermanagement.modules.pt.repository;

import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.modules.pt.entity.PtBooking;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface PtBookingRepository extends JpaRepository<PtBooking, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from PtBooking b where b.id = :id")
    Optional<PtBooking> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"member", "coach", "subscription"})
    @Query("select b from PtBooking b where b.id = :id")
    Optional<PtBooking> findDetailedById(@Param("id") Long id);

    @Query("""
            select count(b) > 0 from PtBooking b
            where b.coach.id = :coachId
              and b.status <> :cancelled
              and b.bookingDate = :date
              and b.startTime < :endTime
              and b.endTime > :startTime
            """)
    boolean existsCoachOverlap(
            @Param("coachId") Long coachId,
            @Param("date") LocalDate date,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("cancelled") PtBookingStatus cancelled
    );

    @Query("""
            select count(b) > 0 from PtBooking b
            where b.member.id = :memberId
              and b.status <> :cancelled
              and b.bookingDate = :date
              and b.startTime < :endTime
              and b.endTime > :startTime
            """)
    boolean existsMemberOverlap(
            @Param("memberId") Long memberId,
            @Param("date") LocalDate date,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("cancelled") PtBookingStatus cancelled
    );

    @Query("""
            select count(b) > 0 from PtBooking b
            where b.coach.id = :coachId
              and b.status = :confirmed
              and b.bookingDate = :date
              and b.startTime < :endTime
              and b.endTime > :startTime
            """)
    boolean existsConfirmedCoachBookingWithin(
            @Param("coachId") Long coachId,
            @Param("date") LocalDate date,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("confirmed") PtBookingStatus confirmed
    );

    @Query("""
            select b from PtBooking b
            where b.coach.id = :coachId
              and b.status <> :cancelled
              and b.bookingDate = :date
            """)
    List<PtBooking> findActiveByCoachAndDate(
            @Param("coachId") Long coachId,
            @Param("date") LocalDate date,
            @Param("cancelled") PtBookingStatus cancelled
    );

    @EntityGraph(attributePaths = {"member", "coach", "subscription"})
    @Query("""
            select b from PtBooking b
            where (:memberId is null or b.member.id = :memberId)
              and (:coachId is null or b.coach.id = :coachId)
              and (:status is null or b.status = :status)
              and (:fromDate is null or b.bookingDate >= :fromDate)
              and (:toDate is null or b.bookingDate <= :toDate)
            order by b.bookingDate desc, b.startTime desc
            """)
    List<PtBooking> search(
            @Param("memberId") Long memberId,
            @Param("coachId") Long coachId,
            @Param("status") PtBookingStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );
}
