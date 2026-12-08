package fpt.sportcentermanagement.modules.facility.dto;

import fpt.sportcentermanagement.modules.facility.entity.Room;

import java.time.Instant;

public record RoomResponse(
        Long id,
        String name,
        String description,
        Integer capacity,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
    public static RoomResponse from(Room room) {
        return new RoomResponse(
                room.getId(),
                room.getName(),
                room.getDescription(),
                room.getCapacity(),
                room.getIsActive(),
                room.getCreatedAt(),
                room.getUpdatedAt()
        );
    }
}
