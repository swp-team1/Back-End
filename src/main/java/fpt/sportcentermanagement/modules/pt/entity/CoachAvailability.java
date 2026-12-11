package fpt.sportcentermanagement.modules.pt.entity;

import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import fpt.sportcentermanagement.modules.user.entity.User;
import jakarta.persistence.CheckConstraint;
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

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Free time window a coach offers for personal-training appointments on a specific date.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "coach_availabilities",
        indexes = {
                @Index(name = "idx_coach_availabilities_coach_date", columnList = "coach_id, available_date")
        },
        check = {
                @CheckConstraint(name = "chk_coach_availabilities_time", constraint = "end_time > start_time")
        }
)
public class CoachAvailability extends BaseSoftDeletableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "coach_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_coach_availabilities_coach")
    )
    private User coach;

    @Column(name = "available_date", nullable = false)
    private LocalDate availableDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;
}
