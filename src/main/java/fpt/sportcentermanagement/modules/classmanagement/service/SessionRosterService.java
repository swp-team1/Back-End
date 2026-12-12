package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;
import fpt.sportcentermanagement.modules.attendance.repository.AttendanceRecordRepository;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.classmanagement.dto.SessionStudentResponse;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * FR-26: roster of confirmed students for a class session, visible to the teaching coach and staff.
 */
@Service
public class SessionRosterService {

    private final ClassSessionRepository sessionRepository;
    private final ClassBookingRepository bookingRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final MemberProfileRepository memberProfileRepository;

    public SessionRosterService(
            ClassSessionRepository sessionRepository,
            ClassBookingRepository bookingRepository,
            AttendanceRecordRepository attendanceRepository) {
        this(sessionRepository, bookingRepository, attendanceRepository, null);
    }

    @Autowired
    public SessionRosterService(
            ClassSessionRepository sessionRepository,
            ClassBookingRepository bookingRepository,
            AttendanceRecordRepository attendanceRepository,
            MemberProfileRepository memberProfileRepository) {
        this.sessionRepository = sessionRepository;
        this.bookingRepository = bookingRepository;
        this.attendanceRepository = attendanceRepository;
        this.memberProfileRepository = memberProfileRepository;
    }

    @Transactional(readOnly = true)
    public List<SessionStudentResponse> listStudents(Long actorId, UserRole role, Long sessionId) {
        ClassSession session = sessionRepository.findByIdAndDeletedAtIsNull(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", sessionId));
        assertCanView(actorId, role, session);

        Map<Long, AttendanceRecord> attendanceByMember = new HashMap<>();
        for (AttendanceRecord record : attendanceRepository.findByClassSessionId(sessionId)) {
            attendanceByMember.put(record.getMember().getId(), record);
        }
        List<ClassBooking> confirmedBookings = bookingRepository
                .findByClassSessionIdAndStatusAndDeletedAtIsNull(sessionId, BookingStatus.CONFIRMED);
        Map<Long, String> fitnessGoalByMember = new HashMap<>();
        if (memberProfileRepository != null) {
            Set<Long> memberIds = new HashSet<>(confirmedBookings.stream()
                    .map(booking -> booking.getMember().getId())
                    .toList());
            memberProfileRepository.findByUserIdIn(memberIds).forEach(profile ->
                    fitnessGoalByMember.put(profile.getUser().getId(), profile.getFitnessGoal()));
        }

        return confirmedBookings.stream()
                .map(booking -> {
                    var member = booking.getMember();
                    AttendanceRecord attendance = attendanceByMember.get(member.getId());
                    return new SessionStudentResponse(
                            booking.getId(),
                            member.getId(),
                            member.getFullName(),
                            member.getEmail(),
                            member.getPhone(),
                            fitnessGoalByMember.get(member.getId()),
                            booking.getStatus(),
                            booking.getBookedAt(),
                            attendance != null ? attendance.getAttendanceStatus() : null,
                            attendance != null ? attendance.getCheckedAt() : null
                    );
                })
                .sorted(Comparator.comparing(
                        (SessionStudentResponse s) -> s.memberName() == null ? "" : s.memberName().toLowerCase()
                ))
                .toList();
    }

    private void assertCanView(Long actorId, UserRole role, ClassSession session) {
        if (role == UserRole.MANAGER || role == UserRole.RECEPTIONIST) {
            return;
        }
        boolean teaches = role == UserRole.COACH
                && (Objects.equals(session.getCoach().getId(), actorId)
                || (session.getSubstituteCoach() != null
                && Objects.equals(session.getSubstituteCoach().getId(), actorId)));
        if (!teaches) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "You cannot view students of this session");
        }
    }
}
