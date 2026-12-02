package fpt.sportcentermanagement.modules.discipline.entity;

import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Sports discipline catalog (e.g., Yoga, Boxing, Swimming, HIIT).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "disciplines",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_disciplines_name", columnNames = "name")
        }
)
public class Discipline extends BaseSoftDeletableEntity {

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = Boolean.TRUE;
}
