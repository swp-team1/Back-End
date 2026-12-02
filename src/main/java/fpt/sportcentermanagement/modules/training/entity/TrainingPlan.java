package fpt.sportcentermanagement.modules.training.entity;

import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import fpt.sportcentermanagement.common.enums.TrainingPlanStatus;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.user.entity.User;
import jakarta.persistence.CheckConstraint;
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

/**
 * Training plan created by a coach for either a single member or a sport class (mutually exclusive).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "training_plans",
        indexes = {
                @Index(name = "idx_training_plans_coach_id", columnList = "coach_id"),
                @Index(name = "idx_training_plans_created_by", columnList = "created_by"),
                @Index(name = "idx_training_plans_member_id", columnList = "member_id"),
                @Index(name = "idx_training_plans_sport_class_id", columnList = "sport_class_id")
        },
        check = {
                @CheckConstraint(
                        name = "chk_training_plans_target",
                        constraint = "(member_id IS NOT NULL AND sport_class_id IS NULL) OR (member_id IS NULL AND sport_class_id IS NOT NULL)"
                ),
                @CheckConstraint(
                        name = "chk_training_plans_dates",
                        constraint = "start_date IS NULL OR end_date IS NULL OR end_date >= start_date"
                )
        }
)
public class TrainingPlan extends BaseSoftDeletableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "coach_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_training_plans_coach")
    )
    private User coach;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "created_by",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_training_plans_created_by")
    )
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "member_id",
            foreignKey = @ForeignKey(name = "fk_training_plans_member")
    )
    private User member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "sport_class_id",
            foreignKey = @ForeignKey(name = "fk_training_plans_sport_class")
    )
    private SportClass sportClass;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "goal", length = 255)
    private String goal;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private TrainingPlanStatus status = TrainingPlanStatus.DRAFT;
}
