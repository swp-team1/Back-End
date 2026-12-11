package fpt.sportcentermanagement.modules.attendance.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.attendance.dto.AttendanceMarkRequest;
import fpt.sportcentermanagement.modules.attendance.dto.AttendanceResponse;
import fpt.sportcentermanagement.modules.attendance.dto.CheckInRequest;
import fpt.sportcentermanagement.modules.attendance.service.AttendanceService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/attendance")
@Tag(name = "Attendance", description = "Staff check-in and member attendance history")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PostMapping("/check-in")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST', 'COACH')")
    public ResponseEntity<ApiResponse<AttendanceResponse>> checkIn(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CheckInRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Attendance recorded",
                attendanceService.checkIn(principal.getId(), principal.getRole(), request)
        ));
    }

    @PutMapping("/sessions/{sessionId}/members/{memberId}")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST', 'COACH')")
    public ResponseEntity<ApiResponse<AttendanceResponse>> markAttendance(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long sessionId,
            @PathVariable Long memberId,
            @Valid @RequestBody AttendanceMarkRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Attendance recorded",
                attendanceService.markAttendance(
                        principal.getId(), principal.getRole(), sessionId, memberId, request.status())
        ));
    }

    @GetMapping("/sessions/{sessionId}")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST', 'COACH')")
    public ResponseEntity<ApiResponse<List<AttendanceResponse>>> listForSession(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long sessionId) {
        return ResponseEntity.ok(ApiResponse.success(
                attendanceService.listForSession(principal.getId(), principal.getRole(), sessionId)
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<List<AttendanceResponse>>> listMine(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(attendanceService.listForMember(principal.getId())));
    }
}
