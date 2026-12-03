package fpt.sportcentermanagement.modules.subscription.repository;

import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MemberSubscriptionRepository extends JpaRepository<MemberSubscription, Long> {

    List<MemberSubscription> findByMemberIdOrderByCreatedAtDesc(Long memberId);

    List<MemberSubscription> findByMemberIdAndStatus(Long memberId, SubscriptionStatus status);

    List<MemberSubscription> findByStatusAndEndDateBefore(SubscriptionStatus status, LocalDate endDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select subscription from MemberSubscription subscription where subscription.id = :id")
    Optional<MemberSubscription> findByIdForUpdate(@Param("id") Long id);
}
