package fpt.sportcentermanagement.modules.booking.repository;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ClassBookingRepository extends JpaRepository<ClassBooking, Long> {

    List<ClassBooking> findByMemberIdOrderByBookedAtDesc(Long memberId);

    Optional<ClassBooking> findByClassSessionIdAndMemberId(Long classSessionId, Long memberId);

    boolean existsByClassSessionIdAndMemberId(Long classSessionId, Long memberId);

    List<ClassBooking> findByClassSessionIdAndStatus(Long classSessionId, BookingStatus status);

    List<ClassBooking> findByClassSessionIdOrderByBookedAtAsc(Long classSessionId);

    long countByClassSessionIdAndStatus(Long classSessionId, BookingStatus status);

    long countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThan(
            BookingStatus status,
            Instant startInclusive,
            Instant endExclusive
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from ClassBooking booking where booking.id = :id")
    Optional<ClassBooking> findByIdForUpdate(@Param("id") Long id);
}
