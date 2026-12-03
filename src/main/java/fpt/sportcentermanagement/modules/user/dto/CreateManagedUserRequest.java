package fpt.sportcentermanagement.modules.user.dto;

import fpt.sportcentermanagement.common.enums.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateManagedUserRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @NotBlank @Size(max = 150) String fullName,
        @Size(max = 30) String phone,
        @NotNull UserRole role,
        @Size(max = 255) String fitnessGoal,
        @Size(max = 50) String experienceLevel,
        @Size(max = 255) String specialization,
        String bio
) {
}
