package fpt.sportcentermanagement.modules.attendance.repository;

import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    List<AttendanceRecord> findByClassSessionId(Long classSessionId);
}
