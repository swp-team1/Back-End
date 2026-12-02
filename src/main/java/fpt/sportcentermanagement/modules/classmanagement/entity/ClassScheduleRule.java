package fpt.sportcentermanagement.modules.classmanagement.entity;

import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import fpt.sportcentermanagement.modules.facility.entity.Room;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Recurring weekly schedule rule used to generate concrete class sessions.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "class_schedule_rules",
        indexes = {
                @Index(name = "idx_class_schedule_rules_sport_class_id", columnList = "sport_class_id"),
                @Index(name = "idx_class_schedule_rules_coach_id", columnList = "coach_id"),
                @Index(name = "idx_class_schedule_rules_room_id", columnList = "room_id")
        },
        check = {
                @CheckConstraint(name = "chk_class_schedule_rules_time", constraint = "end_time > start_time"),
                @CheckConstraint(name = "chk_class_schedule_rules_effective_dates", constraint = "effective_until IS NULL OR effective_until >= effective_from")
        }
)
public class ClassScheduleRule extends BaseSoftDeletableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "sport_class_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_class_schedule_rules_sport_class")
    )
    private SportClass sportClass;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 16)
    private DayOfWeek dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_until")
    private LocalDate effectiveUntil;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "coach_id",
            foreignKey = @ForeignKey(name = "fk_class_schedule_rules_coach")
    )
    private User coach;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "room_id",
            foreignKey = @ForeignKey(name = "fk_class_schedule_rules_room")
    )
    private Room room;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = Boolean.TRUE;
}
