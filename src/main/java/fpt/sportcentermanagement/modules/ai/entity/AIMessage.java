package fpt.sportcentermanagement.modules.ai.entity;

import fpt.sportcentermanagement.common.audit.BaseCreatedEntity;
import fpt.sportcentermanagement.common.enums.AIMessageSenderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Individual message stored within an AI Assistant conversation.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "ai_messages",
        indexes = {
                @Index(name = "idx_ai_messages_conversation_id", columnList = "conversation_id")
        }
)
public class AIMessage extends BaseCreatedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "conversation_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_ai_messages_conversation")
    )
    private AIConversation conversation;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender_type", nullable = false, length = 20)
    private AIMessageSenderType senderType;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;
}
