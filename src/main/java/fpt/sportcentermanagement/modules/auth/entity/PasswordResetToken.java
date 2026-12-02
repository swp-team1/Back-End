package fpt.sportcentermanagement.modules.auth.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fpt.sportcentermanagement.common.audit.BaseCreatedEntity;
import fpt.sportcentermanagement.modules.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * Hashed password reset token with expiration and single-use timestamp.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "password_reset_tokens",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_password_reset_tokens_token_hash", columnNames = "token_hash")
        },
        indexes = {
                @Index(name = "idx_password_reset_tokens_user_id", columnList = "user_id")
        }
)
public class PasswordResetToken extends BaseCreatedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_password_reset_tokens_user")
    )
    private User user;

    @JsonIgnore
    @Column(name = "token_hash", nullable = false, length = 255)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;
}
