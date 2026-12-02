package fpt.sportcentermanagement.modules.subscription.repository;

import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MemberSubscriptionRepository extends JpaRepository<MemberSubscription, Long> {

    List<MemberSubscription> findByMemberId(Long memberId);

    List<MemberSubscription> findByMemberIdAndStatus(Long memberId, SubscriptionStatus status);
}
