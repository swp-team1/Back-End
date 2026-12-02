package fpt.sportcentermanagement.modules.user.dto;

import jakarta.validation.constraints.Size;

public record UpdateMyProfileRequest(
        @Size(min = 1, max = 150, message = "Full name must be between 1 and 150 characters")
        String fullName,

        @Size(max = 30, message = "Phone must not exceed 30 characters")
        String phone,

        @Size(max = 255, message = "Fitness goal must not exceed 255 characters")
        String fitnessGoal,

        @Size(max = 50, message = "Experience level must not exceed 50 characters")
        String experienceLevel,

        @Size(max = 255, message = "Specialization must not exceed 255 characters")
        String specialization,

        String bio
) {
}
