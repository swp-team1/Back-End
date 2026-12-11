package fpt.sportcentermanagement.modules.membership.entity;

import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import fpt.sportcentermanagement.common.enums.PackageType;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Configurable membership package catalog offered by the sports center.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "membership_packages",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_membership_packages_name", columnNames = "name")
        },
        indexes = {
                @Index(name = "idx_membership_packages_is_active", columnList = "is_active")
        },
        check = {
                @CheckConstraint(name = "chk_membership_packages_price", constraint = "price >= 0"),
                @CheckConstraint(name = "chk_membership_packages_duration_days", constraint = "duration_days > 0"),
                @CheckConstraint(name = "chk_membership_packages_session_limit", constraint = "session_limit IS NULL OR session_limit > 0")
        }
)
public class MembershipPackage extends BaseSoftDeletableEntity {

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "duration_days", nullable = false)
    private Integer durationDays;

    @Column(name = "session_limit")
    private Integer sessionLimit;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = Boolean.TRUE;

    @Enumerated(EnumType.STRING)
    @Column(name = "package_type", nullable = false, length = 30)
    private PackageType packageType = PackageType.GROUP_CLASS;

    @Column(name = "session_duration_minutes")
    private Integer sessionDurationMinutes;
}
