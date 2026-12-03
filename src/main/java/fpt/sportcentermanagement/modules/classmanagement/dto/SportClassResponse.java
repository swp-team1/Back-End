package fpt.sportcentermanagement.modules.classmanagement.dto;

public record SportClassResponse(
        Long id,
        String name,
        String description,
        Long disciplineId,
        Integer maxCapacity,
        Boolean isActive
) {
}
