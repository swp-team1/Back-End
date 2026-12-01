package fpt.sportcentermanagement.modules.ai.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import fpt.sportcentermanagement.modules.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * AI Assistant conversation thread owned by a member.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "ai_conversations",
        indexes = {
                @Index(name = "idx_ai_conversations_member_id", columnList = "member_id")
        }
)
public class AIConversation extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "member_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_ai_conversations_member")
    )
    private User member;

    @Column(name = "title", nullable = false, length = 200)
    private String title;
}
