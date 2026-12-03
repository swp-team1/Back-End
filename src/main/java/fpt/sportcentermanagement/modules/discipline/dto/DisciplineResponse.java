package fpt.sportcentermanagement.modules.discipline.dto;

public record DisciplineResponse(
        Long id,
        String name,
        String description,
        Boolean isActive
) {
}
