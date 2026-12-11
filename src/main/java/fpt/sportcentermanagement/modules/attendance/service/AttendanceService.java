package fpt.sportcentermanagement.modules.attendance.service;

import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.attendance.dto.AttendanceResponse;
import fpt.sportcentermanagement.modules.attendance.dto.CheckInRequest;
import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;
import fpt.sportcentermanagement.modules.attendance.repository.AttendanceRecordRepository;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

@Service
public class AttendanceService {

    private final AttendanceRecordRepository attendanceRepository;
    private final ClassSessionRepository sessionRepository;
    private final ClassBookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ZoneId centerZone;

    public AttendanceService(
            AttendanceRecordRepository attendanceRepository,
            ClassSessionRepository sessionRepository,
            ClassBookingRepository bookingRepository,
            UserRepository userRepository,
            @org.springframework.beans.factory.annotation.Value("${app.center.time-zone:Asia/Ho_Chi_Minh}")
            String centerTimeZone) {
        this.attendanceRepository = attendanceRepository;
        this.sessionRepository = sessionRepository;
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional
    public AttendanceResponse checkIn(Long staffId, UserRole staffRole, CheckInRequest request) {
        ClassSession session = sessionRepository.findByIdForUpdate(request.classSessionId())
                .orElseThrow(() -> new ResourceNotFoundException("Class session", request.classSessionId()));
        return markAttendanceLocked(staffId, staffRole, session, request.memberId(), AttendanceStatus.PRESENT);
    }

    @Transactional
    public AttendanceResponse markAttendance(
            Long staffId, UserRole staffRole, Long sessionId, Long memberId, AttendanceStatus status) {
        if (status == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Attendance status is required");
        }
        ClassSession session = sessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", sessionId));
        return markAttendanceLocked(staffId, staffRole, session, memberId, status);
    }

    private AttendanceResponse markAttendanceLocked(
            Long staffId, UserRole staffRole, ClassSession session, Long memberId, AttendanceStatus status) {
        ensureStaffCanManageSession(staffId, staffRole, session);
        if (session.getStatus() != ClassSessionStatus.SCHEDULED
                || !session.getSessionDate().equals(LocalDate.now(centerZone))) {
            throw new BusinessException(HttpStatus.CONFLICT, "Check-in is only available on a scheduled session date");
        }
        var member = userRepository.findByIdAndDeletedAtIsNull(memberId)
                .filter(user -> user.getRole() == UserRole.MEMBER)
                .orElseThrow(() -> new ResourceNotFoundException("Member", memberId));
        if (!bookingRepository.hasActiveBooking(
                session.getId(),
                member.getId(),
                BookingStatus.CONFIRMED
        )) {
            throw new BusinessException(HttpStatus.CONFLICT, "Member has no confirmed booking for this session");
        }
        if (attendanceRepository.findByClassSessionIdAndMemberId(session.getId(), member.getId()).isPresent()) {
            throw new BusinessException(HttpStatus.CONFLICT, "Attendance has already been recorded");
        }

        AttendanceRecord attendance = new AttendanceRecord();
        attendance.setClassSession(session);
        attendance.setMember(member);
        attendance.setMarkedBy(userRepository.findByIdAndDeletedAtIsNull(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("User", staffId)));
        attendance.setAttendanceStatus(status);
        attendance.setCheckedAt(Instant.now());
        return AttendanceResponse.from(attendanceRepository.save(attendance));
    }

    @Transactional(readOnly = true)
    public List<AttendanceResponse> listForSession(Long staffId, UserRole staffRole, Long sessionId) {
        ClassSession session = sessionRepository.findByIdAndDeletedAtIsNull(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", sessionId));
        ensureStaffCanManageSession(staffId, staffRole, session);
        return attendanceRepository.findByClassSessionId(sessionId).stream()
                .map(AttendanceResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AttendanceResponse> listForMember(Long memberId) {
        return attendanceRepository.findByMemberIdOrderByCheckedAtDesc(memberId).stream()
                .map(AttendanceResponse::from)
                .toList();
    }

    private void ensureStaffCanManageSession(Long staffId, UserRole role, ClassSession session) {
        if (role == UserRole.MANAGER || role == UserRole.RECEPTIONIST) {
            return;
        }
        if (role != UserRole.COACH
                || (!Objects.equals(session.getCoach().getId(), staffId)
                && (session.getSubstituteCoach() == null
                || !Objects.equals(session.getSubstituteCoach().getId(), staffId)))) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "You cannot manage attendance for this session");
        }
    }
}
