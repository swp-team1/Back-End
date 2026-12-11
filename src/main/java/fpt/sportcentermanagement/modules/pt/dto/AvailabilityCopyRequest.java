package fpt.sportcentermanagement.modules.pt.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record AvailabilityCopyRequest(
        Long coachId,
        @NotNull LocalDate sourceDate,
        @NotEmpty @Size(max = 60) List<@NotNull LocalDate> targetDates
) {
}
