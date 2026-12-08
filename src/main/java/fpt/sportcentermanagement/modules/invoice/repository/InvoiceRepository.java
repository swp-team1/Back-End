package fpt.sportcentermanagement.modules.invoice.repository;

import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByInvoiceNumber(String invoiceNumber);

    Optional<Invoice> findByPaymentId(Long paymentId);

    List<Invoice> findByPaymentSubscriptionMemberIdOrderByIssuedAtDesc(Long memberId);
}
