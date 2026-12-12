package fpt.sportcentermanagement.modules.invoice.entity;

import fpt.sportcentermanagement.common.audit.BaseCreatedEntity;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import jakarta.persistence.CheckConstraint;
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

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Immutable financial invoice snapshot issued for a paid transaction (1-1 with Payment).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "invoices",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_invoices_payment_id", columnNames = "payment_id"),
                @UniqueConstraint(name = "uk_invoices_invoice_number", columnNames = "invoice_number")
        },
        check = {
                @CheckConstraint(name = "chk_invoices_total_amount", constraint = "total_amount >= 0")
        }
)
public class Invoice extends BaseCreatedEntity {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "payment_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_invoices_payment")
    )
    private Payment payment;

    @Column(name = "invoice_number", nullable = false, length = 64)
    private String invoiceNumber;

    @Column(name = "membership_package_name", nullable = false, length = 120)
    private String membershipPackageName;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;
}
