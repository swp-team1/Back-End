package fpt.sportcentermanagement.modules.ai.dto;

import fpt.sportcentermanagement.common.enums.AIConversationType;
import fpt.sportcentermanagement.modules.ai.entity.AIConversation;

import java.time.Instant;

public record AIConversationResponse(
        Long id,
        AIConversationType type,
        String title,
        Instant updatedAt
) {
    public static AIConversationResponse from(AIConversation conversation) {
        return new AIConversationResponse(
                conversation.getId(),
                conversation.getType(),
                conversation.getTitle(),
                conversation.getUpdatedAt()
        );
    }
}
