package fpt.sportcentermanagement.common.audit;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Base mapped superclass extending {@link BaseAuditableEntity} with soft-delete support.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class BaseSoftDeletableEntity extends BaseAuditableEntity {

    @Column(name = "deleted_at")
    private Instant deletedAt;

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void softDelete(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }
}
