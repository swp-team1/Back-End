package fpt.sportcentermanagement.modules.ai.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import fpt.sportcentermanagement.common.enums.AIConversationType;
import fpt.sportcentermanagement.modules.user.entity.User;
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
 * AI conversation thread supporting both recommendation and interactive assistant modes.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "ai_conversations",
        indexes = {
                @Index(name = "idx_ai_conversations_member_id", columnList = "member_id"),
                @Index(name = "idx_ai_conversations_type", columnList = "type")
        }
)
public class AIConversation extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "member_id",
            foreignKey = @ForeignKey(name = "fk_ai_conversations_member")
    )
    private User member;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private AIConversationType type = AIConversationType.ASSISTANT;

    @Column(name = "title", nullable = false, length = 200)
    private String title;
}
