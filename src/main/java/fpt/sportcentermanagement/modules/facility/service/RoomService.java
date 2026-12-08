package fpt.sportcentermanagement.modules.facility.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.facility.dto.RoomRequest;
import fpt.sportcentermanagement.modules.facility.dto.RoomResponse;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class RoomService {

    private final RoomRepository roomRepository;

    public RoomService(RoomRepository roomRepository) {
        this.roomRepository = roomRepository;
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
        Room room = findActive(id);
        String name = request.name().trim();
        if (roomRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Room with this name already exists");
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
        Room room = findActive(id);
        room.setIsActive(Boolean.FALSE);
        room.softDelete(Instant.now());
        roomRepository.save(room);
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
