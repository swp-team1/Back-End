package fpt.sportcentermanagement.modules.attendance.dto;

import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import jakarta.validation.constraints.NotNull;

public record AttendanceMarkRequest(@NotNull AttendanceStatus status) {
}
