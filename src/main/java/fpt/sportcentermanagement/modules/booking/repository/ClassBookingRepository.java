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

    @EntityGraph(attributePaths = {"classSession", "classSession.sportClass"})
    List<ClassBooking> findByMemberIdAndDeletedAtIsNullOrderByBookedAtDesc(Long memberId);

    long countByStatusAndBookedAtGreaterThanEqualAndBookedAtLessThanAndDeletedAtIsNull(
            BookingStatus status,
            Instant from,
            Instant through
    );
}
