package fpt.sportcentermanagement.modules.pt.dto;

import java.util.List;

public record AvailabilityCopyResponse(List<AvailabilityResponse> created, int skipped) {
}
