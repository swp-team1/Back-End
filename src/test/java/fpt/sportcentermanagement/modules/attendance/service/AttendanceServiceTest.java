package fpt.sportcentermanagement.modules.attendance.service;

import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.attendance.dto.CheckInRequest;
import fpt.sportcentermanagement.modules.attendance.entity.AttendanceRecord;
import fpt.sportcentermanagement.modules.attendance.repository.AttendanceRecordRepository;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AttendanceServiceTest {

    private final AttendanceRecordRepository attendanceRepository = mock(AttendanceRecordRepository.class);
    private final ClassSessionRepository sessionRepository = mock(ClassSessionRepository.class);
    private final ClassBookingRepository bookingRepository = mock(ClassBookingRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AttendanceService service = new AttendanceService(
            attendanceRepository,
            sessionRepository,
            bookingRepository,
            userRepository,
            "Asia/Ho_Chi_Minh"
    );

    @Test
    void checksInBookedMemberForCoachOwnedSession() {
        User coach = user(1L, UserRole.COACH);
        User member = user(2L, UserRole.MEMBER);
        ClassSession session = session(coach);
        when(sessionRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(session));
        when(userRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(member));
        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(coach));
        when(bookingRepository.hasActiveBooking(10L, 2L, BookingStatus.CONFIRMED)).thenReturn(true);
        when(attendanceRepository.findByClassSessionIdAndMemberId(10L, 2L)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AttendanceRecord.class))).thenAnswer(invocation -> {
            AttendanceRecord record = invocation.getArgument(0);
            record.setId(50L);
            return record;
        });

        var response = service.checkIn(1L, UserRole.COACH, new CheckInRequest(10L, 2L));

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.status()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(response.memberId()).isEqualTo(2L);
    }

    @Test
    void canRecordAbsentForConfirmedMemberOnSessionDate() {
        User coach = user(1L, UserRole.COACH);
        User member = user(2L, UserRole.MEMBER);
        when(sessionRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(session(coach)));
        when(userRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(member));
        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(coach));
        when(bookingRepository.hasActiveBooking(10L, 2L, BookingStatus.CONFIRMED)).thenReturn(true);
        when(attendanceRepository.findByClassSessionIdAndMemberId(10L, 2L)).thenReturn(Optional.empty());
        when(attendanceRepository.save(any(AttendanceRecord.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.markAttendance(1L, UserRole.COACH, 10L, 2L, AttendanceStatus.ABSENT);

        assertThat(response.status()).isEqualTo(AttendanceStatus.ABSENT);
    }

    @Test
    void rejectsCheckInWithoutConfirmedBooking() {
        User coach = user(1L, UserRole.COACH);
        when(sessionRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(session(coach)));
        when(userRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(user(2L, UserRole.MEMBER)));
        when(bookingRepository.hasActiveBooking(10L, 2L, BookingStatus.CONFIRMED)).thenReturn(false);

        assertThatThrownBy(() -> service.checkIn(1L, UserRole.COACH, new CheckInRequest(10L, 2L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("confirmed booking");

        verify(attendanceRepository, never()).save(any(AttendanceRecord.class));
    }

    @Test
    void rejectsCoachWhoDoesNotOwnTheSession() {
        User scheduledCoach = user(1L, UserRole.COACH);
        when(sessionRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(session(scheduledCoach)));

        assertThatThrownBy(() -> service.checkIn(99L, UserRole.COACH, new CheckInRequest(10L, 2L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cannot manage attendance");

        verify(bookingRepository, never()).hasActiveBooking(any(), any(), any());
    }

    private User user(Long id, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        user.setFullName("Test user");
        return user;
    }

    private ClassSession session(User coach) {
        ClassSession session = new ClassSession();
        session.setId(10L);
        session.setCoach(coach);
        session.setStatus(ClassSessionStatus.SCHEDULED);
        session.setSessionDate(LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")));
        session.setStartTime(LocalTime.of(9, 0));
        session.setEndTime(LocalTime.of(10, 0));
        return session;
    }
}
