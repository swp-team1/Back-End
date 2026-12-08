package fpt.sportcentermanagement.modules.attendance.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CheckInRequest(
        @NotNull @Positive Long classSessionId,
        @NotNull @Positive Long memberId
) {
}
