package fpt.sportcentermanagement.modules.booking.repository;

import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassBookingRepository extends JpaRepository<ClassBooking, Long> {

    List<ClassBooking> findByMemberId(Long memberId);

    boolean existsByClassSessionIdAndMemberId(Long classSessionId, Long memberId);
}
