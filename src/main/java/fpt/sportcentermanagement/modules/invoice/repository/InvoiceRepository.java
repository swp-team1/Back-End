package fpt.sportcentermanagement.modules.invoice.repository;

import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByInvoiceNumber(String invoiceNumber);

    Optional<Invoice> findByPaymentId(Long paymentId);

    @Query("""
            select invoice from Invoice invoice
            where invoice.payment.subscription.member.id = :memberId
            order by invoice.issuedAt desc
            """)
    List<Invoice> findByMemberIdOrderByIssuedAtDesc(@Param("memberId") Long memberId);
}
