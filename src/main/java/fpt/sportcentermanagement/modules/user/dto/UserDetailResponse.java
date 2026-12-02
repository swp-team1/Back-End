package fpt.sportcentermanagement.modules.user.dto;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.user.entity.CoachProfile;
import fpt.sportcentermanagement.modules.user.entity.MemberProfile;
import fpt.sportcentermanagement.modules.user.entity.User;

import java.time.Instant;

/**
 * Full non-sensitive user view including optional member or coach profile details.
 */
public record UserDetailResponse(
        Long id,
        String email,
        String fullName,
        String phone,
        UserRole role,
        AccountStatus accountStatus,
        Instant lastLoginAt,
        Instant createdAt,
        Instant updatedAt,
        MemberProfileResponse memberProfile,
        CoachProfileResponse coachProfile
) {
    public record MemberProfileResponse(Long id, String fitnessGoal, String experienceLevel) {
        public static MemberProfileResponse from(MemberProfile profile) {
            return profile == null ? null : new MemberProfileResponse(
                    profile.getId(),
                    profile.getFitnessGoal(),
                    profile.getExperienceLevel()
            );
        }
    }

    public record CoachProfileResponse(Long id, String specialization, String bio) {
        public static CoachProfileResponse from(CoachProfile profile) {
            return profile == null ? null : new CoachProfileResponse(
                    profile.getId(),
                    profile.getSpecialization(),
                    profile.getBio()
            );
        }
    }

    public static UserDetailResponse from(User user, MemberProfile memberProfile, CoachProfile coachProfile) {
        return new UserDetailResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getRole(),
                user.getAccountStatus(),
                user.getLastLoginAt(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                MemberProfileResponse.from(memberProfile),
                CoachProfileResponse.from(coachProfile)
        );
    }
}
