package fpt.sportcentermanagement.modules.classmanagement.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record GenerateSessionsRequest(
        @NotNull LocalDate fromDate,
        @NotNull LocalDate throughDate
) {
}
