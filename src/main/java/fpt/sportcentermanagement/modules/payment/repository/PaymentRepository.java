package fpt.sportcentermanagement.modules.payment.repository;

import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findBySubscriptionId(Long subscriptionId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    List<Payment> findBySubscriptionIdAndStatus(Long subscriptionId, PaymentStatus status);

    List<Payment> findBySubscriptionMemberIdOrderByCreatedAtDesc(Long memberId);

    boolean existsBySubscriptionIdAndStatus(Long subscriptionId, PaymentStatus status);

    @Query("""
            select coalesce(sum(payment.amount), 0)
            from Payment payment
            where payment.subscription.id = :subscriptionId
              and payment.status = :status
            """)
    BigDecimal sumAmountBySubscriptionIdAndStatus(
            @Param("subscriptionId") Long subscriptionId,
            @Param("status") PaymentStatus status
    );

    long countByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThan(
            PaymentStatus status,
            Instant startInclusive,
            Instant endExclusive
    );

    @Query("""
            select coalesce(sum(payment.amount), 0)
            from Payment payment
            where payment.status = :status
              and payment.paidAt >= :startInclusive
              and payment.paidAt < :endExclusive
            """)
    BigDecimal sumAmountByStatusAndPaidAtRange(
            @Param("status") PaymentStatus status,
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);
}
