package fpt.sportcentermanagement.modules.auth.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import fpt.sportcentermanagement.common.audit.BaseCreatedEntity;
import fpt.sportcentermanagement.common.enums.OtpPurpose;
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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Hashed 6-digit email OTP with expiration, attempt tracking, and single-use consumption.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "email_otp_tokens",
        indexes = {
                @Index(name = "idx_email_otp_tokens_email_purpose", columnList = "email, purpose"),
                @Index(name = "idx_email_otp_tokens_expires_at", columnList = "expires_at")
        }
)
public class EmailOtpToken extends BaseCreatedEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "user_id",
            foreignKey = @ForeignKey(name = "fk_email_otp_tokens_user")
    )
    private User user;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 30)
    private OtpPurpose purpose;

    @JsonIgnore
    @Column(name = "code_hash", nullable = false, length = 255)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "attempts", nullable = false)
    private int attempts = 0;
}
