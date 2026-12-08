package fpt.sportcentermanagement.modules.ai.dto;

import fpt.sportcentermanagement.common.enums.AIMessageSenderType;
import fpt.sportcentermanagement.modules.ai.entity.AIMessage;

import java.time.Instant;

public record AIMessageResponse(
        Long id,
        AIMessageSenderType sender,
        String content,
        Instant createdAt
) {
    public static AIMessageResponse from(AIMessage message) {
        return new AIMessageResponse(
                message.getId(),
                message.getSenderType(),
                message.getContent(),
                message.getCreatedAt()
        );
    }
}
