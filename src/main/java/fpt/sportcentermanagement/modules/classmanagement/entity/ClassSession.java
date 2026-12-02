package fpt.sportcentermanagement.modules.classmanagement.entity;

import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Concrete scheduled class session at a specific date, time range, room, and coach.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "class_sessions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_class_sessions_class_date_start",
                        columnNames = {"sport_class_id", "session_date", "start_time"}
                )
        },
        indexes = {
                @Index(name = "idx_class_sessions_sport_class_id", columnList = "sport_class_id"),
                @Index(name = "idx_class_sessions_schedule_rule_id", columnList = "schedule_rule_id"),
                @Index(name = "idx_class_sessions_coach_id", columnList = "coach_id"),
                @Index(name = "idx_class_sessions_substitute_coach_id", columnList = "substitute_coach_id"),
                @Index(name = "idx_class_sessions_room_id", columnList = "room_id"),
                @Index(name = "idx_class_sessions_session_date", columnList = "session_date"),
                @Index(name = "idx_class_sessions_status", columnList = "status")
        },
        check = {
                @CheckConstraint(name = "chk_class_sessions_time", constraint = "end_time > start_time"),
                @CheckConstraint(name = "chk_class_sessions_capacity", constraint = "capacity > 0"),
                @CheckConstraint(
                        name = "chk_class_sessions_current_bookings",
                        constraint = "current_bookings >= 0 AND current_bookings <= capacity"
                )
        }
)
public class ClassSession extends BaseSoftDeletableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "sport_class_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_class_sessions_sport_class")
    )
    private SportClass sportClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "schedule_rule_id",
            foreignKey = @ForeignKey(name = "fk_class_sessions_schedule_rule")
    )
    private ClassScheduleRule scheduleRule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "coach_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_class_sessions_coach")
    )
    private User coach;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "substitute_coach_id",
            foreignKey = @ForeignKey(name = "fk_class_sessions_substitute_coach")
    )
    private User substituteCoach;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "room_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_class_sessions_room")
    )
    private Room room;

    @Column(name = "session_date", nullable = false)
    private LocalDate sessionDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "capacity", nullable = false)
    private Integer capacity;

    @Column(name = "current_bookings", nullable = false)
    private Integer currentBookings = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ClassSessionStatus status = ClassSessionStatus.SCHEDULED;
}
