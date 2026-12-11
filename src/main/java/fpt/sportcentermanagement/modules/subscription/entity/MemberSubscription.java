package fpt.sportcentermanagement.modules.subscription.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Member subscription snapshot preserving purchased package terms and remaining credits.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "member_subscriptions",
        indexes = {
                @Index(name = "idx_member_subscriptions_member_id", columnList = "member_id"),
                @Index(name = "idx_member_subscriptions_package_id", columnList = "membership_package_id"),
                @Index(name = "idx_member_subscriptions_status", columnList = "status"),
                @Index(name = "idx_member_subscriptions_end_date", columnList = "end_date")
        },
        check = {
                @CheckConstraint(name = "chk_member_subscriptions_dates", constraint = "end_date >= start_date"),
                @CheckConstraint(name = "chk_member_subscriptions_remaining_sessions", constraint = "remaining_sessions IS NULL OR remaining_sessions >= 0"),
                @CheckConstraint(name = "chk_member_subscriptions_price_at_purchase", constraint = "price_at_purchase >= 0"),
                @CheckConstraint(name = "chk_member_subscriptions_duration_days", constraint = "duration_days_at_purchase > 0"),
                @CheckConstraint(name = "chk_member_subscriptions_session_limit", constraint = "session_limit_at_purchase IS NULL OR session_limit_at_purchase > 0")
        }
)
public class MemberSubscription extends BaseAuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "member_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_member_subscriptions_member")
    )
    private User member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "membership_package_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_member_subscriptions_package")
    )
    private MembershipPackage membershipPackage;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SubscriptionStatus status = SubscriptionStatus.PENDING_PAYMENT;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "remaining_sessions")
    private Integer remainingSessions;

    @Column(name = "price_at_purchase", nullable = false, precision = 12, scale = 2)
    private BigDecimal priceAtPurchase;

    @Column(name = "duration_days_at_purchase", nullable = false)
    private Integer durationDaysAtPurchase;

    @Column(name = "session_limit_at_purchase")
    private Integer sessionLimitAtPurchase;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "package_type_at_purchase", nullable = false, length = 30)
    private PackageType packageTypeAtPurchase = PackageType.GROUP_CLASS;

    @Column(name = "session_duration_minutes_at_purchase")
    private Integer sessionDurationMinutesAtPurchase;
}
