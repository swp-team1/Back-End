package fpt.sportcentermanagement.modules.classmanagement.dto;

import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;

import java.time.Instant;

public record SportClassResponse(
        Long id,
        String name,
        String description,
        Long disciplineId,
        String disciplineName,
        Integer maxCapacity,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
    public static SportClassResponse from(SportClass sportClass) {
        return new SportClassResponse(
                sportClass.getId(),
                sportClass.getName(),
                sportClass.getDescription(),
                sportClass.getDiscipline().getId(),
                sportClass.getDiscipline().getName(),
                sportClass.getMaxCapacity(),
                sportClass.getIsActive(),
                sportClass.getCreatedAt(),
                sportClass.getUpdatedAt()
        );
    }
}
