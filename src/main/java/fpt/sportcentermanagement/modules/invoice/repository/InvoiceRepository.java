package fpt.sportcentermanagement.modules.invoice.repository;

import fpt.sportcentermanagement.modules.invoice.entity.Invoice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    Optional<Invoice> findByInvoiceNumber(String invoiceNumber);

    @EntityGraph(attributePaths = {
            "payment", "payment.receivedBy", "payment.subscription", "payment.subscription.member", "payment.subscription.membershipPackage"
    })
    Optional<Invoice> findByPaymentId(Long paymentId);

    @EntityGraph(attributePaths = {
            "payment", "payment.receivedBy", "payment.subscription", "payment.subscription.member", "payment.subscription.membershipPackage"
    })
    Optional<Invoice> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"payment", "payment.subscription", "payment.subscription.member"})
    List<Invoice> findByPaymentSubscriptionMemberIdOrderByIssuedAtDesc(Long memberId);

    @EntityGraph(attributePaths = {"payment", "payment.subscription", "payment.subscription.member"})
    List<Invoice> findAllByOrderByIssuedAtDesc();
}
