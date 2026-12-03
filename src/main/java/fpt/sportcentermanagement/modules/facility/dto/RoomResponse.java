package fpt.sportcentermanagement.modules.facility.dto;

public record RoomResponse(
        Long id,
        String name,
        String description,
        Integer capacity,
        Boolean isActive
) {
}
