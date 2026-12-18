package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassRequest;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.discipline.repository.DisciplineRepository;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SportClassServiceTest {

    @Mock
    private SportClassRepository sportClassRepository;

    @Mock
    private DisciplineRepository disciplineRepository;

    @Mock
    private ClassSessionRepository sessionRepository;

    @Mock
    private ClassBookingRepository bookingRepository;

    private SportClassService service;
    private SportClass sportClass;
    private ClassSession session;
    private Discipline discipline;

    @BeforeEach
    void setUp() {
        service = new SportClassService(
                sportClassRepository,
                disciplineRepository,
                sessionRepository,
                bookingRepository,
                "Asia/Ho_Chi_Minh"
        );

        discipline = new Discipline();
        discipline.setId(2L);
        discipline.setName("Yoga");
        discipline.setIsActive(true);

        sportClass = new SportClass();
        sportClass.setId(1L);
        sportClass.setName("Yoga class");
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(10);
        sportClass.setIsActive(true);

        Room room = new Room();
        room.setCapacity(10);

        session = new ClassSession();
        session.setId(3L);
        session.setSessionDate(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1));
        session.setStartTime(java.time.LocalTime.of(12, 0));
        session.setRoom(room);
        session.setCapacity(10);
        session.setCurrentBookings(2);
        session.setStatus(ClassSessionStatus.SCHEDULED);

        when(sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(sportClass));
        org.mockito.Mockito.lenient()
                .when(disciplineRepository.findByIdAndDeletedAtIsNull(2L))
                .thenReturn(Optional.of(discipline));
        when(sessionRepository.findUpcomingSessionsForSportClassForUpdate(
                1L, ClassSessionStatus.SCHEDULED, LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
        )).thenReturn(List.of(session));
    }

    @Test
    void rejectsCapacityReductionBelowConfirmedBookingsWithoutChangingEntities() {
        when(bookingRepository.countByClassSessionIdAndStatusAndDeletedAtIsNull(3L, BookingStatus.CONFIRMED))
                .thenReturn(2L);

        assertThatThrownBy(() -> service.update(1L, new SportClassRequest("Yoga class", null, 2L, 1, true)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        assertThat(sportClass.getMaxCapacity()).isEqualTo(10);
        assertThat(session.getCapacity()).isEqualTo(10);
        assertThat(session.getCurrentBookings()).isEqualTo(2);
        verify(sportClassRepository, never()).save(any(SportClass.class));
        verify(sessionRepository, never()).save(any(ClassSession.class));
    }

    @Test
    void reducesFutureSessionCapacityWhenConfirmedBookingsFit() {
        when(bookingRepository.countByClassSessionIdAndStatusAndDeletedAtIsNull(3L, BookingStatus.CONFIRMED))
                .thenReturn(1L);
        when(sportClassRepository.save(any(SportClass.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(sessionRepository.save(any(ClassSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.update(1L, new SportClassRequest("Yoga class", null, 2L, 1, true));

        assertThat(sportClass.getMaxCapacity()).isEqualTo(1);
        assertThat(session.getCapacity()).isEqualTo(1);
        assertThat(session.getCurrentBookings()).isEqualTo(1);
        verify(sessionRepository).save(session);
        verify(sportClassRepository).save(sportClass);
    }

    @Test
    void rejectsDeletingSportClassWithUpcomingScheduledSessions() {
        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(sportClassRepository, never()).save(any(SportClass.class));
    }
}
