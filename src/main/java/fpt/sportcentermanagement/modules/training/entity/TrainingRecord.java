package fpt.sportcentermanagement.modules.training.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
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
 * Recorded workout outcome and coach feedback for a member under a training plan.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "training_records",
        indexes = {
                @Index(name = "idx_training_records_plan_id", columnList = "training_plan_id"),
                @Index(name = "idx_training_records_member_id", columnList = "member_id"),
                @Index(name = "idx_training_records_coach_id", columnList = "coach_id"),
                @Index(name = "idx_training_records_session_id", columnList = "class_session_id")
        }
)
public class TrainingRecord extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "training_plan_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_training_records_plan")
    )
    private TrainingPlan trainingPlan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "member_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_training_records_member")
    )
    private User member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "coach_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_training_records_coach")
    )
    private User coach;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "class_session_id",
            foreignKey = @ForeignKey(name = "fk_training_records_session")
    )
    private ClassSession classSession;

    @Column(name = "result", columnDefinition = "TEXT")
    private String result;

    @Column(name = "coach_comment", columnDefinition = "TEXT")
    private String coachComment;

    @Column(name = "progress_note", columnDefinition = "TEXT")
    private String progressNote;
}
