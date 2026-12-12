package fpt.sportcentermanagement.modules.classmanagement.dto;

import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;

import java.time.Instant;

public record SessionStudentResponse(
        Long bookingId,
        Long memberId,
        String memberName,
        String memberEmail,
        String memberPhone,
        String fitnessGoal,
        BookingStatus bookingStatus,
        Instant bookedAt,
        AttendanceStatus attendanceStatus,
        Instant checkedAt
) {
}
