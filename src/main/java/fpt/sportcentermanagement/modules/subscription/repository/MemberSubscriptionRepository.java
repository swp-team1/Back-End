package fpt.sportcentermanagement.modules.subscription.repository;

import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MemberSubscriptionRepository extends JpaRepository<MemberSubscription, Long> {

    List<MemberSubscription> findByMemberId(Long memberId);

    List<MemberSubscription> findByMemberIdAndStatus(Long memberId, SubscriptionStatus status);

    List<MemberSubscription> findByMemberIdAndStatusIn(
            Long memberId,
            Collection<SubscriptionStatus> statuses
    );

    boolean existsByMemberIdAndStatus(Long memberId, SubscriptionStatus status);

    boolean existsByMemberIdAndStatusAndPackageTypeAtPurchase(
            Long memberId,
            SubscriptionStatus status,
            PackageType packageType
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select subscription from MemberSubscription subscription
            where subscription.member.id = :memberId
              and subscription.status = :status
              and subscription.packageTypeAtPurchase = fpt.sportcentermanagement.common.enums.PackageType.GROUP_CLASS
              and subscription.startDate <= :date
              and subscription.endDate >= :date
              and (subscription.remainingSessions is null or subscription.remainingSessions > 0)
            order by subscription.endDate asc, subscription.id asc
            """)
    List<MemberSubscription> findValidGroupSubscriptionsForBooking(
            @Param("memberId") Long memberId,
            @Param("status") SubscriptionStatus status,
            @Param("date") LocalDate date
    );

    @Query("""
            select subscription.id from MemberSubscription subscription
            where subscription.status = :status
              and subscription.startDate <= :date
              and subscription.endDate >= :date
            """)
    List<Long> findIdsByStatusAndActiveOnDate(
            @Param("status") SubscriptionStatus status,
            @Param("date") LocalDate date
    );

    @Query("""
            select subscription.id from MemberSubscription subscription
            where subscription.status in :statuses and subscription.endDate < :date
            """)
    List<Long> findIdsByStatusInAndEndDateBefore(
            @Param("statuses") Collection<SubscriptionStatus> statuses,
            @Param("date") LocalDate date
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select subscription from MemberSubscription subscription where subscription.id = :id")
    Optional<MemberSubscription> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select s.createdAt from MemberSubscription s
            where s.createdAt >= :from
              and s.createdAt < :through
            """)
    List<Instant> findCreatedAtInRange(
            @Param("from") Instant from,
            @Param("through") Instant through
    );
}
