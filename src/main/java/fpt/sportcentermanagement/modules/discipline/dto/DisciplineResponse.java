package fpt.sportcentermanagement.modules.discipline.dto;

import fpt.sportcentermanagement.modules.discipline.entity.Discipline;

import java.time.Instant;

public record DisciplineResponse(
        Long id,
        String name,
        String description,
        Boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
    public static DisciplineResponse from(Discipline discipline) {
        return new DisciplineResponse(
                discipline.getId(),
                discipline.getName(),
                discipline.getDescription(),
                discipline.getIsActive(),
                discipline.getCreatedAt(),
                discipline.getUpdatedAt()
        );
    }
}
