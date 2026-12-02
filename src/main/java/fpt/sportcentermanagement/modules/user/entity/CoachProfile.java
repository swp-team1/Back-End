package fpt.sportcentermanagement.modules.user.entity;

import fpt.sportcentermanagement.common.audit.BaseAuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Extended specialization profile for users with the COACH role (1 - 0..1 relationship with User).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "coach_profiles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_coach_profiles_user_id", columnNames = "user_id")
        }
)
public class CoachProfile extends BaseAuditableEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_coach_profiles_user")
    )
    private User user;

    @Column(name = "specialization", length = 255)
    private String specialization;

    @Column(name = "bio", columnDefinition = "TEXT")
    private String bio;
}
