package fpt.sportcentermanagement.modules.payment.repository;

import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {

    List<Payment> findBySubscriptionId(Long subscriptionId);

    @EntityGraph(attributePaths = {"subscription", "subscription.member"})
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    @Override
    @EntityGraph(attributePaths = {"subscription", "subscription.member"})
    Optional<Payment> findById(Long id);

    @EntityGraph(attributePaths = {"subscription", "subscription.member", "subscription.membershipPackage"})
    List<Payment> findBySubscriptionMemberIdOrderByCreatedAtDesc(Long memberId);

    @Override
    @EntityGraph(attributePaths = {"subscription", "subscription.member", "subscription.membershipPackage"})
    Page<Payment> findAll(Specification<Payment> spec, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"subscription", "subscription.member", "subscription.membershipPackage"})
    List<Payment> findAll(Specification<Payment> spec, Sort sort);

    boolean existsBySubscriptionIdAndStatus(Long subscriptionId, PaymentStatus status);

    boolean existsByTransactionReferenceAndIdNot(String transactionReference, Long id);

    @Query("select payment.subscription.id from Payment payment where payment.id = :id")
    Optional<Long> findSubscriptionIdById(@Param("id") Long id);

    @Query("select payment.subscription.id from Payment payment where payment.transactionReference = :txRef")
    Optional<Long> findSubscriptionIdByTransactionReference(@Param("txRef") String txRef);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select payment from Payment payment where payment.transactionReference = :txRef")
    Optional<Payment> findByTransactionReferenceForUpdate(@Param("txRef") String txRef);

    @Query("""
            select payment.id from Payment payment
            where payment.status = :status
              and (
                (payment.expiresAt is not null and payment.expiresAt < :now)
                or (payment.expiresAt is null and payment.createdAt < :fallbackCutoff)
              )
            """)
    List<Long> findExpiredPendingIds(
            @Param("status") PaymentStatus status,
            @Param("now") Instant now,
            @Param("fallbackCutoff") Instant fallbackCutoff
    );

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

    @Query("""
            select payment.method, count(payment), coalesce(sum(payment.amount), 0)
            from Payment payment
            where payment.status = :status
              and payment.paidAt >= :from
              and payment.paidAt < :through
            group by payment.method
            """)
    List<Object[]> summarizePaidByMethod(
            @Param("status") PaymentStatus status,
            @Param("from") Instant from,
            @Param("through") Instant through
    );

    @Query("""
            select pkg.id, pkg.name, count(payment), coalesce(sum(payment.amount), 0)
            from Payment payment
            join payment.subscription sub
            join sub.membershipPackage pkg
            where payment.status = :status
              and payment.paidAt >= :from
              and payment.paidAt < :through
            group by pkg.id, pkg.name
            order by sum(payment.amount) desc
            """)
    List<Object[]> summarizePaidByPackage(
            @Param("status") PaymentStatus status,
            @Param("from") Instant from,
            @Param("through") Instant through
    );

    @Query("""
            select payment from Payment payment
            where payment.status = :status
              and payment.paidAt >= :from
              and payment.paidAt < :through
            order by payment.paidAt asc
            """)
    List<Payment> findPaidInRange(
            @Param("status") PaymentStatus status,
            @Param("from") Instant from,
            @Param("through") Instant through
    );
}
