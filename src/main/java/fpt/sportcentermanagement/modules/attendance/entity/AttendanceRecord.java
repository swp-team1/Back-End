package fpt.sportcentermanagement.modules.attendance.entity;

import fpt.sportcentermanagement.common.audit.BaseCreatedEntity;
import fpt.sportcentermanagement.common.enums.AttendanceStatus;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Attendance tracking record for a member in a specific class session.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "attendance_records",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_attendance_records_session_member", columnNames = {"class_session_id", "member_id"})
        },
        indexes = {
                @Index(name = "idx_attendance_records_session_id", columnList = "class_session_id"),
                @Index(name = "idx_attendance_records_member_id", columnList = "member_id")
        }
)
public class AttendanceRecord extends BaseCreatedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "class_session_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_attendance_records_session")
    )
    private ClassSession classSession;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "member_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_attendance_records_member")
    )
    private User member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "checked_by_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_attendance_records_checked_by")
    )
    private User checkedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_status", nullable = false, length = 20)
    private AttendanceStatus attendanceStatus;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;
}
