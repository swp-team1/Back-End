package fpt.sportcentermanagement.modules.payment.repository;

import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findBySubscriptionId(Long subscriptionId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    List<Payment> findBySubscriptionMemberIdOrderByCreatedAtDesc(Long memberId);

    boolean existsBySubscriptionIdAndStatus(Long subscriptionId, PaymentStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.transactionReference = :txRef")
    Optional<Payment> findByTransactionReferenceForUpdate(@Param("txRef") String txRef);

    @Query("""
            select coalesce(sum(payment.amount), 0)
            from Payment payment
            where payment.status = :status
              and payment.paidAt >= :from
              and payment.paidAt < :through
            """)
    BigDecimal sumAmountByStatusAndPaidAt(
            @Param("status") PaymentStatus status,
            @Param("from") Instant from,
            @Param("through") Instant through
    );

    long countByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan(
            PaymentStatus status,
            Instant from,
            Instant through
    );
}
