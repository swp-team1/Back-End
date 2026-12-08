package fpt.sportcentermanagement.modules.training.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import fpt.sportcentermanagement.common.enums.TrainingAssignmentStatus;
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

import java.time.LocalDate;
import java.time.Instant;

/**
 * Specific workout task or assignment belonging to a training plan.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "training_plan_assignments",
        indexes = {
                @Index(name = "idx_training_plan_assignments_plan_id", columnList = "training_plan_id"),
                @Index(name = "idx_training_plan_assignments_member_id", columnList = "member_id")
        }
)
public class TrainingPlanAssignment extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "training_plan_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_training_plan_assignments_plan")
    )
    private TrainingPlan trainingPlan;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "member_id",
            foreignKey = @ForeignKey(name = "fk_training_plan_assignments_member")
    )
    private User member;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private TrainingAssignmentStatus status = TrainingAssignmentStatus.ASSIGNED;

    @Column(name = "completed_at")
    private Instant completedAt;
}
