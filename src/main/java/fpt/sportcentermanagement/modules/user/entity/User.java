package fpt.sportcentermanagement.modules.user.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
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

import java.time.Instant;

/**
 * Core system account entity covering all roles (MANAGER, COACH, MEMBER, RECEPTIONIST).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_users_email", columnNames = "email")
        },
        indexes = {
                @Index(name = "idx_users_role", columnList = "role"),
                @Index(name = "idx_users_account_status", columnList = "account_status"),
                @Index(name = "idx_users_deleted_at", columnList = "deleted_at")
        }
)
public class User extends BaseSoftDeletableEntity {

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @JsonIgnore
    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "phone", length = 30)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 30)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_status", nullable = false, length = 30)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }
}
