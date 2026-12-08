package fpt.sportcentermanagement.modules.ai.dto;

import jakarta.validation.constraints.Size;

public record WorkoutRecommendationRequest(
        @Size(max = 1000) String preferences
) {
}
