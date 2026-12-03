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

import java.util.List;

@Service
public class RoomService {

    private final RoomRepository roomRepository;

    public RoomService(RoomRepository roomRepository) {
        this.roomRepository = roomRepository;
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> getActiveRooms() {
        return roomRepository.findByIsActiveTrue().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<RoomResponse> getAllRooms() {
        return roomRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public RoomResponse create(RoomRequest request) {
        ensureUniqueName(request.name(), null);
        Room room = new Room();
        apply(room, request);
        return toResponse(roomRepository.save(room));
    }

    @Transactional
    public RoomResponse update(Long id, RoomRequest request) {
        Room room = findById(id);
        ensureUniqueName(request.name(), id);
        apply(room, request);
        return toResponse(roomRepository.save(room));
    }

    @Transactional
    public void deactivate(Long id) {
        findById(id).setIsActive(Boolean.FALSE);
    }

    private Room findById(Long id) {
        return roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Room", id));
    }

    private void ensureUniqueName(String name, Long currentId) {
        boolean exists = currentId == null
                ? roomRepository.existsByNameIgnoreCase(name.trim())
                : roomRepository.existsByNameIgnoreCaseAndIdNot(name.trim(), currentId);
        if (exists) {
            throw new BusinessException(HttpStatus.CONFLICT, "Room name is already in use");
        }
    }

    private void apply(Room room, RoomRequest request) {
        room.setName(request.name().trim());
        room.setDescription(request.description());
        room.setCapacity(request.capacity());
        room.setIsActive(request.isActive());
    }

    private RoomResponse toResponse(Room room) {
        return new RoomResponse(
                room.getId(),
                room.getName(),
                room.getDescription(),
                room.getCapacity(),
                room.getIsActive()
        );
    }
}
