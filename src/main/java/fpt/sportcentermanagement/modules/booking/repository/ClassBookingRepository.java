package fpt.sportcentermanagement.modules.booking.repository;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.user.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface ClassBookingRepository extends JpaRepository<ClassBooking, Long> {

    List<ClassBooking> findByMemberId(Long memberId);

    boolean existsByClassSessionIdAndMemberId(Long classSessionId, Long memberId);

    boolean existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
            Long classSessionId,
            Long memberId,
            BookingStatus status
    );

    @Query("""
            select case when count(booking) > 0 then true else false end
            from ClassBooking booking
            where booking.member.id = :memberId
              and booking.status = :status
              and booking.deletedAt is null
              and booking.classSession.deletedAt is null
              and booking.classSession.status = fpt.sportcentermanagement.common.enums.ClassSessionStatus.SCHEDULED
              and booking.classSession.sessionDate = :sessionDate
              and booking.classSession.startTime < :sessionEnd
              and booking.classSession.endTime > :sessionStart
            """)
    boolean existsOverlappingBooking(
            @Param("memberId") Long memberId,
            @Param("status") BookingStatus status,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("sessionStart") LocalTime sessionStart,
            @Param("sessionEnd") LocalTime sessionEnd
    );

    @Query("""
            select case when count(booking) > 0 then true else false end
            from ClassBooking booking
            where booking.classSession.id = :sessionId
              and booking.member.id = :memberId
              and booking.status = :status
              and booking.deletedAt is null
              and booking.classSession.deletedAt is null
            """)
    boolean hasActiveBooking(
            @Param("sessionId") Long sessionId,
            @Param("memberId") Long memberId,
            @Param("status") BookingStatus status
    );

    @Query("""
            select case when count(booking) > 0 then true else false end
            from ClassBooking booking
            where booking.classSession.sportClass.id = :sportClassId
              and booking.member.id = :memberId
              and booking.status = :status
              and booking.deletedAt is null
              and booking.classSession.deletedAt is null
            """)
    boolean hasActiveBookingForClass(
            @Param("sportClassId") Long sportClassId,
            @Param("memberId") Long memberId,
            @Param("status") BookingStatus status
    );

    @Query("""
            select distinct booking.member
            from ClassBooking booking
            where booking.classSession.sportClass.id = :sportClassId
              and booking.status = :status
              and booking.deletedAt is null
              and booking.classSession.deletedAt is null
              and booking.member.deletedAt is null
              and booking.member.role = fpt.sportcentermanagement.common.enums.UserRole.MEMBER
            order by booking.member.fullName asc, booking.member.id asc
            """)
    List<User> findDistinctMembersBySportClassAndStatus(
            @Param("sportClassId") Long sportClassId,
            @Param("status") BookingStatus status
    );

    @EntityGraph(attributePaths = {"classSession", "classSession.sportClass", "member", "subscription"})
    List<ClassBooking> findByMemberIdAndDeletedAtIsNullOrderByBookedAtDesc(Long memberId);

    @EntityGraph(attributePaths = {"classSession", "classSession.sportClass", "member", "subscription"})
    List<ClassBooking> findByClassSessionIdAndStatusAndDeletedAtIsNull(Long classSessionId, BookingStatus status);

    @EntityGraph(attributePaths = {"classSession", "classSession.sportClass", "member", "subscription"})
    List<ClassBooking> findByDeletedAtIsNullOrderByBookedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from ClassBooking b where b.id = :id and b.deletedAt is null")
    Optional<ClassBooking> findByIdForUpdate(@Param("id") Long id);

    @Modifying(flushAutomatically = true)
    @Query("update ClassBooking b set b.status = fpt.sportcentermanagement.common.enums.BookingStatus.CANCELLED "
            + "where b.id = :id and b.status = fpt.sportcentermanagement.common.enums.BookingStatus.CONFIRMED "
            + "and b.deletedAt is null")
    int cancelIfConfirmed(@Param("id") Long id);

    long countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThanAndDeletedAtIsNull(
            BookingStatus status,
            Instant from,
            Instant through
    );

    long countByClassSessionIdAndStatusAndDeletedAtIsNull(Long classSessionId, BookingStatus status);

    @Query("""
            select count(b) > 0 from ClassBooking b
            where b.member.id = :memberId
              and b.status = :status
              and b.deletedAt is null
              and b.classSession.deletedAt is null
              and b.classSession.status <> :cancelledSession
              and b.classSession.sessionDate = :date
              and b.classSession.startTime < :endTime
              and b.classSession.endTime > :startTime
              and (:excludeSessionId is null or b.classSession.id <> :excludeSessionId)
            """)
    boolean existsMemberSessionOverlap(
            @Param("memberId") Long memberId,
            @Param("date") java.time.LocalDate date,
            @Param("startTime") java.time.LocalTime startTime,
            @Param("endTime") java.time.LocalTime endTime,
            @Param("status") BookingStatus status,
            @Param("cancelledSession") fpt.sportcentermanagement.common.enums.ClassSessionStatus cancelledSession,
            @Param("excludeSessionId") Long excludeSessionId
    );
}
