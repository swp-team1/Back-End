package fpt.sportcentermanagement.modules.booking.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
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
 * Member booking for a concrete class session using an active subscription.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "class_bookings",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_class_bookings_session_member", columnNames = {"class_session_id", "member_id"})
        },
        indexes = {
                @Index(name = "idx_class_bookings_session_id", columnList = "class_session_id"),
                @Index(name = "idx_class_bookings_member_id", columnList = "member_id"),
                @Index(name = "idx_class_bookings_subscription_id", columnList = "subscription_id"),
                @Index(name = "idx_class_bookings_status", columnList = "status")
        }
)
public class ClassBooking extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "class_session_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_class_bookings_session")
    )
    private ClassSession classSession;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "member_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_class_bookings_member")
    )
    private User member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "subscription_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_class_bookings_subscription")
    )
    private MemberSubscription subscription;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "created_by_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_class_bookings_created_by")
    )
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "cancelled_by_id",
            foreignKey = @ForeignKey(name = "fk_class_bookings_cancelled_by")
    )
    private User cancelledBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private BookingStatus status = BookingStatus.CONFIRMED;

    @Column(name = "booked_at", nullable = false)
    private Instant bookedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "credit_status", nullable = false, length = 30)
    private BookingCreditStatus creditStatus = BookingCreditStatus.NOT_APPLICABLE;
}
