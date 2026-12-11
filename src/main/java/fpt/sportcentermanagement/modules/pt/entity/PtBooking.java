package fpt.sportcentermanagement.modules.pt.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.common.enums.PtCreditStatus;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * One-to-one personal-training appointment between a coach and a member, paid with a PT subscription credit.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "pt_bookings",
        indexes = {
                @Index(name = "idx_pt_bookings_coach_date", columnList = "coach_id, booking_date"),
                @Index(name = "idx_pt_bookings_member_date", columnList = "member_id, booking_date"),
                @Index(name = "idx_pt_bookings_subscription_id", columnList = "subscription_id"),
                @Index(name = "idx_pt_bookings_status", columnList = "status")
        },
        check = {
                @CheckConstraint(name = "chk_pt_bookings_time", constraint = "end_time > start_time")
        }
)
public class PtBooking extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_pt_bookings_member"))
    private User member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coach_id", nullable = false, foreignKey = @ForeignKey(name = "fk_pt_bookings_coach"))
    private User coach;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "subscription_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_pt_bookings_subscription")
    )
    private MemberSubscription subscription;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false, foreignKey = @ForeignKey(name = "fk_pt_bookings_created_by"))
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by_id", foreignKey = @ForeignKey(name = "fk_pt_bookings_cancelled_by"))
    private User cancelledBy;

    @Column(name = "booking_date", nullable = false)
    private LocalDate bookingDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PtBookingStatus status = PtBookingStatus.CONFIRMED;

    @Enumerated(EnumType.STRING)
    @Column(name = "credit_status", nullable = false, length = 30)
    private PtCreditStatus creditStatus = PtCreditStatus.DEDUCTED;

    @Column(name = "booked_at", nullable = false)
    private Instant bookedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Column(name = "notes", length = 500)
    private String notes;
}
