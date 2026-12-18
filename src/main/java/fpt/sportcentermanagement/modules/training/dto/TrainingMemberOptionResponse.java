package fpt.sportcentermanagement.modules.training.dto;

import fpt.sportcentermanagement.modules.user.entity.User;

public record TrainingMemberOptionResponse(Long id, String fullName) {
    public static TrainingMemberOptionResponse from(User user) {
        return new TrainingMemberOptionResponse(user.getId(), user.getFullName());
    }
}
