package fpt.sportcentermanagement.modules.facility.service;

import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.facility.dto.RoomRequest;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.LocalTime;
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
class RoomServiceTest {

    private static final ZoneId CENTER_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private ClassSessionRepository sessionRepository;

    private RoomService service;
    private Room room;

    @BeforeEach
    void setUp() {
        service = new RoomService(roomRepository, sessionRepository, CENTER_ZONE.getId());

        room = new Room();
        room.setId(1L);
        room.setName("Studio A");
        room.setCapacity(18);
        room.setIsActive(true);

        when(roomRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(room));
        org.mockito.Mockito.lenient()
                .when(roomRepository.existsByNameIgnoreCaseAndIdNot("Studio A", 1L))
                .thenReturn(false);
    }

    @Test
    void rejectsCapacityReductionBelowUpcomingSessionCapacity() {
        ClassSession upcoming = session(10L, LocalDate.now(CENTER_ZONE).plusDays(1), LocalTime.of(10, 0), 10);
        when(sessionRepository.findUpcomingSessionsForRoomForUpdate(
                1L, ClassSessionStatus.SCHEDULED, LocalDate.now(CENTER_ZONE)
        )).thenReturn(List.of(upcoming));

        assertThatThrownBy(() -> service.update(1L, new RoomRequest("Studio A", null, 5, true)))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        assertThat(room.getCapacity()).isEqualTo(18);
        verify(roomRepository, never()).save(any(Room.class));
    }

    @Test
    void allowsCapacityReductionWhenUpcomingSessionFitsAndIgnoresStartedSessions() {
        LocalDate today = LocalDate.now(CENTER_ZONE);
        ClassSession upcomingFitting = session(10L, today.plusDays(1), LocalTime.of(10, 0), 10);
        ClassSession alreadyStartedToday = session(11L, today, LocalTime.of(0, 0), 15);
        when(sessionRepository.findUpcomingSessionsForRoomForUpdate(
                1L, ClassSessionStatus.SCHEDULED, today
        )).thenReturn(List.of(alreadyStartedToday, upcomingFitting));
        when(roomRepository.save(any(Room.class))).thenAnswer(inv -> inv.getArgument(0));

        var response = service.update(1L, new RoomRequest("Studio A", null, 10, true));

        assertThat(response.capacity()).isEqualTo(10);
        verify(roomRepository).save(room);
    }

    @Test
    void rejectsDeletingRoomWithUpcomingScheduledSessions() {
        ClassSession upcoming = session(10L, LocalDate.now(CENTER_ZONE).plusDays(1), LocalTime.of(10, 0), 10);
        when(sessionRepository.findUpcomingSessionsForRoomForUpdate(
                1L, ClassSessionStatus.SCHEDULED, LocalDate.now(CENTER_ZONE)
        )).thenReturn(List.of(upcoming));

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        verify(roomRepository, never()).save(any(Room.class));
    }

    private ClassSession session(Long id, LocalDate date, LocalTime start, int capacity) {
        ClassSession s = new ClassSession();
        s.setId(id);
        s.setSessionDate(date);
        s.setStartTime(start);
        s.setCapacity(capacity);
        s.setStatus(ClassSessionStatus.SCHEDULED);
        return s;
    }
}
