package fpt.sportcentermanagement.modules.facility.entity;

import fpt.sportcentermanagement.common.audit.BaseSoftDeletableEntity;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Physical training room or court in the sports center.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "rooms",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_rooms_name", columnNames = "name")
        },
        check = {
                @CheckConstraint(name = "chk_rooms_capacity", constraint = "capacity > 0")
        }
)
public class Room extends BaseSoftDeletableEntity {

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "capacity", nullable = false)
    private Integer capacity;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = Boolean.TRUE;
}
