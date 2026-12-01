package fpt.sportcentermanagement.modules.support.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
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
 * Member support ticket created by a member or receptionist and handled by staff.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "support_requests",
        indexes = {
                @Index(name = "idx_support_requests_member_id", columnList = "member_id"),
                @Index(name = "idx_support_requests_assigned_to_id", columnList = "assigned_to_id"),
                @Index(name = "idx_support_requests_status", columnList = "status")
        }
)
public class SupportRequest extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "member_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_support_requests_member")
    )
    private User member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "created_by_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_support_requests_created_by")
    )
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "assigned_to_id",
            foreignKey = @ForeignKey(name = "fk_support_requests_assigned_to")
    )
    private User assignedTo;

    @Column(name = "subject", nullable = false, length = 200)
    private String subject;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SupportRequestStatus status = SupportRequestStatus.OPEN;

    @Column(name = "resolution", columnDefinition = "TEXT")
    private String resolution;
}
