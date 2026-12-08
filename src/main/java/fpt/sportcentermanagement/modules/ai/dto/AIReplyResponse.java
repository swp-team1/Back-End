package fpt.sportcentermanagement.modules.ai.dto;

import java.time.Instant;

public record AIReplyResponse(Long conversationId, String reply, Instant createdAt) {
}
