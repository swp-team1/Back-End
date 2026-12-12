package fpt.sportcentermanagement.modules.attendance.repository;

import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    List<AttendanceRecord> findByClassSessionId(Long classSessionId);

    List<AttendanceRecord> findByMemberIdOrderByCheckedAtDesc(Long memberId);

    Optional<AttendanceRecord> findByClassSessionIdAndMemberId(Long classSessionId, Long memberId);

    boolean existsByClassSessionId(Long classSessionId);
}
