package fpt.sportcentermanagement.modules.attendance.dto;

import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record AttendanceResponse(
        Long id,
        Long classSessionId,
        LocalDate sessionDate,
        LocalTime startTime,
        Long memberId,
        String memberName,
        AttendanceStatus status,
        Instant checkedAt,
        Long markedById
) {
    public static AttendanceResponse from(AttendanceRecord record) {
        return new AttendanceResponse(
                record.getId(),
                record.getClassSession().getId(),
                record.getClassSession().getSessionDate(),
                record.getClassSession().getStartTime(),
                record.getMember().getId(),
                record.getMember().getFullName(),
                record.getAttendanceStatus(),
                record.getCheckedAt(),
                record.getMarkedBy().getId()
        );
    }
}
