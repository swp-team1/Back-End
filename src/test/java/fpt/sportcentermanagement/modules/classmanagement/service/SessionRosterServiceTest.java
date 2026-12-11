package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;
import fpt.sportcentermanagement.modules.attendance.repository.AttendanceRecordRepository;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SessionRosterServiceTest {

    private final ClassSessionRepository sessionRepository = mock(ClassSessionRepository.class);
    private final ClassBookingRepository bookingRepository = mock(ClassBookingRepository.class);
    private final AttendanceRecordRepository attendanceRepository = mock(AttendanceRecordRepository.class);
    private final SessionRosterService service =
            new SessionRosterService(sessionRepository, bookingRepository, attendanceRepository);

    @Test
    void coachSeesConfirmedStudentsWithAttendanceStatus() {
        User coach = user(1L, "Coach", UserRole.COACH);
        User bao = user(3L, "Bao", UserRole.MEMBER);
        User an = user(2L, "An", UserRole.MEMBER);
        ClassSession session = session(coach, null);
        when(sessionRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(session));
        when(bookingRepository.findByClassSessionIdAndStatusAndDeletedAtIsNull(10L, BookingStatus.CONFIRMED))
                .thenReturn(List.of(booking(100L, bao), booking(101L, an)));
        AttendanceRecord record = new AttendanceRecord();
        record.setMember(an);
        record.setAttendanceStatus(AttendanceStatus.PRESENT);
        record.setCheckedAt(Instant.parse("2026-12-10T01:00:00Z"));
        when(attendanceRepository.findByClassSessionId(10L)).thenReturn(List.of(record));

        var students = service.listStudents(1L, UserRole.COACH, 10L);

        assertThat(students).extracting("memberName").containsExactly("An", "Bao");
        assertThat(students.get(0).attendanceStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(students.get(1).attendanceStatus()).isNull();
    }

    @Test
    void substituteCoachAndStaffAreAllowedButOtherCoachIsForbidden() {
        User coach = user(1L, "Coach", UserRole.COACH);
        User sub = user(5L, "Sub", UserRole.COACH);
        when(sessionRepository.findByIdAndDeletedAtIsNull(10L)).thenReturn(Optional.of(session(coach, sub)));
        when(bookingRepository.findByClassSessionIdAndStatusAndDeletedAtIsNull(10L, BookingStatus.CONFIRMED))
                .thenReturn(List.of());

        assertThat(service.listStudents(5L, UserRole.COACH, 10L)).isEmpty();
        assertThat(service.listStudents(9L, UserRole.RECEPTIONIST, 10L)).isEmpty();
        assertThat(service.listStudents(9L, UserRole.MANAGER, 10L)).isEmpty();
        assertThatThrownBy(() -> service.listStudents(99L, UserRole.COACH, 10L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cannot view students");
        assertThatThrownBy(() -> service.listStudents(2L, UserRole.MEMBER, 10L))
                .isInstanceOf(BusinessException.class);
    }

    private ClassBooking booking(Long id, User member) {
        ClassBooking booking = new ClassBooking();
        booking.setId(id);
        booking.setMember(member);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setBookedAt(Instant.parse("2026-12-09T01:00:00Z"));
        return booking;
    }

    private ClassSession session(User coach, User substitute) {
        ClassSession session = new ClassSession();
        session.setId(10L);
        session.setCoach(coach);
        session.setSubstituteCoach(substitute);
        return session;
    }

    private User user(Long id, String name, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setFullName(name);
        user.setEmail(name.toLowerCase() + "@example.com");
        user.setRole(role);
        return user;
    }
}
