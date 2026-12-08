package fpt.sportcentermanagement.modules.booking.repository;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.time.Instant;

public interface ClassBookingRepository extends JpaRepository<ClassBooking, Long> {

    List<ClassBooking> findByMemberId(Long memberId);

    boolean existsByClassSessionIdAndMemberId(Long classSessionId, Long memberId);

    boolean existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
            Long classSessionId,
            Long memberId,
            BookingStatus status
    );

    @org.springframework.data.jpa.repository.Query("""
            select case when count(booking) > 0 then true else false end
            from ClassBooking booking
            where booking.classSession.id = :sessionId
              and booking.member.id = :memberId
              and booking.status = :status
              and booking.deletedAt is null
              and booking.classSession.deletedAt is null
            """)
    boolean hasActiveBooking(
            @org.springframework.data.repository.query.Param("sessionId") Long sessionId,
            @org.springframework.data.repository.query.Param("memberId") Long memberId,
            @org.springframework.data.repository.query.Param("status") BookingStatus status
    );

    @org.springframework.data.jpa.repository.Query("""
            select case when count(booking) > 0 then true else false end
            from ClassBooking booking
            where booking.classSession.sportClass.id = :sportClassId
              and booking.member.id = :memberId
              and booking.status = :status
              and booking.deletedAt is null
              and booking.classSession.deletedAt is null
            """)
    boolean hasActiveBookingForClass(
            @org.springframework.data.repository.query.Param("sportClassId") Long sportClassId,
            @org.springframework.data.repository.query.Param("memberId") Long memberId,
            @org.springframework.data.repository.query.Param("status") BookingStatus status
    );

    @EntityGraph(attributePaths = {"classSession", "classSession.sportClass"})
    List<ClassBooking> findByMemberIdAndDeletedAtIsNullOrderByBookedAtDesc(Long memberId);

    long countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThanAndDeletedAtIsNull(
            BookingStatus status,
            Instant from,
            Instant through
    );
}
