package fpt.sportcentermanagement.modules.classmanagement.entity;

import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Sport class template belonging to a discipline.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "sport_classes",
        indexes = {
                @Index(name = "idx_sport_classes_discipline_id", columnList = "discipline_id"),
                @Index(name = "idx_sport_classes_is_active", columnList = "is_active")
        },
        check = {
                @CheckConstraint(name = "chk_sport_classes_max_capacity", constraint = "max_capacity > 0")
        }
)
public class SportClass extends BaseSoftDeletableEntity {

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "discipline_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_sport_classes_discipline")
    )
    private Discipline discipline;

    @Column(name = "max_capacity", nullable = false)
    private Integer maxCapacity;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = Boolean.TRUE;
}
