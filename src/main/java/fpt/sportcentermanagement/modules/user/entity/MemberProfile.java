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
 * Extended profile for users with the MEMBER role (1 - 0..1 relationship with User).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "member_profiles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_member_profiles_user_id", columnNames = "user_id")
        }
)
public class MemberProfile extends BaseAuditableEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_member_profiles_user")
    )
    private User user;

    @Column(name = "fitness_goal", length = 255)
    private String fitnessGoal;

    @Column(name = "experience_level", length = 50)
    private String experienceLevel;
}
