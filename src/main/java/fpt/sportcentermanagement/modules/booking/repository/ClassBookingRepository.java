package fpt.sportcentermanagement.modules.booking.repository;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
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

    @EntityGraph(attributePaths = {"classSession", "classSession.sportClass", "member", "subscription"})
    List<ClassBooking> findByMemberIdAndDeletedAtIsNullOrderByBookedAtDesc(Long memberId);

    @EntityGraph(attributePaths = {"classSession", "classSession.sportClass", "member", "subscription"})
    List<ClassBooking> findByClassSessionIdAndStatusAndDeletedAtIsNull(Long classSessionId, BookingStatus status);

    @EntityGraph(attributePaths = {"classSession", "classSession.sportClass", "member", "subscription"})
    List<ClassBooking> findByDeletedAtIsNullOrderByBookedAtDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from ClassBooking b where b.id = :id and b.deletedAt is null")
    Optional<ClassBooking> findByIdForUpdate(@Param("id") Long id);

    long countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThanAndDeletedAtIsNull(
            BookingStatus status,
            Instant from,
            Instant through
    );

    long countByClassSessionIdAndStatusAndDeletedAtIsNull(Long classSessionId, BookingStatus status);
}
