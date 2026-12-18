package fpt.sportcentermanagement.modules.facility.service;

import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.facility.dto.RoomRequest;
import fpt.sportcentermanagement.modules.facility.dto.RoomResponse;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
public class RoomService {

    private final RoomRepository roomRepository;
    private final ClassSessionRepository sessionRepository;
    private final ZoneId centerZone;

    public RoomService(
            RoomRepository roomRepository,
            ClassSessionRepository sessionRepository,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.roomRepository = roomRepository;
        this.sessionRepository = sessionRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> list(boolean activeOnly) {
        List<Room> rooms = activeOnly
                ? roomRepository.findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc()
                : roomRepository.findByDeletedAtIsNullOrderByNameAsc();
        return rooms.stream().map(RoomResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public RoomResponse get(Long id) {
        return RoomResponse.from(findActive(id));
    }

    @Transactional
    public RoomResponse create(RoomRequest request) {
        String name = request.name().trim();
        if (roomRepository.existsByNameIgnoreCase(name)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Room with this name already exists");
        }
        Room room = new Room();
        room.setName(name);
        room.setDescription(trimToNull(request.description()));
        room.setCapacity(request.capacity());
        room.setIsActive(request.isActive() != null ? request.isActive() : Boolean.TRUE);
        return RoomResponse.from(roomRepository.save(room));
    }

    @Transactional
    public RoomResponse update(Long id, RoomRequest request) {
        Room room = roomRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Room", id));
        String name = request.name().trim();
        if (roomRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Room with this name already exists");
        }
        if (request.capacity() < room.getCapacity()) {
            assertCapacityFitsUpcomingSessions(id, request.capacity());
        }
        room.setName(name);
        room.setDescription(trimToNull(request.description()));
        room.setCapacity(request.capacity());
        if (request.isActive() != null) {
            room.setIsActive(request.isActive());
        }
        return RoomResponse.from(roomRepository.save(room));
    }

    @Transactional
    public void delete(Long id) {
        Room room = roomRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Room", id));
        assertNoUpcomingScheduledSessions(id);
        room.setIsActive(Boolean.FALSE);
        room.softDelete(Instant.now());
        roomRepository.save(room);
    }

    private void assertNoUpcomingScheduledSessions(Long roomId) {
        LocalDateTime now = LocalDateTime.now(centerZone);
        List<ClassSession> upcomingSessions = sessionRepository.findUpcomingSessionsForRoomForUpdate(
                roomId,
                ClassSessionStatus.SCHEDULED,
                now.toLocalDate()
        );
        for (ClassSession session : upcomingSessions) {
            if (LocalDateTime.of(session.getSessionDate(), session.getStartTime()).isAfter(now)) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "Cannot delete room with upcoming scheduled session " + session.getId()
                );
            }
        }
    }

    private void assertCapacityFitsUpcomingSessions(Long roomId, int newCapacity) {
        LocalDateTime now = LocalDateTime.now(centerZone);
        List<ClassSession> upcomingSessions = sessionRepository.findUpcomingSessionsForRoomForUpdate(
                roomId,
                ClassSessionStatus.SCHEDULED,
                LocalDate.now(centerZone)
        );
        for (ClassSession session : upcomingSessions) {
            if (!LocalDateTime.of(session.getSessionDate(), session.getStartTime()).isAfter(now)) {
                continue;
            }
            if (session.getCapacity() > newCapacity) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "Cannot reduce room capacity to " + newCapacity + "; upcoming session "
                                + session.getId() + " has capacity " + session.getCapacity()
                );
            }
        }
    }

    private Room findActive(Long id) {
        return roomRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Room", id));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
