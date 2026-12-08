package fpt.sportcentermanagement.modules.subscription.service;

import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import fpt.sportcentermanagement.modules.subscription.dto.CreateSubscriptionRequest;
import fpt.sportcentermanagement.modules.subscription.dto.SubscriptionResponse;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class MemberSubscriptionService {

    private final MembershipPackageRepository packageRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final ZoneId centerZone;

    public MemberSubscriptionService(
            MembershipPackageRepository packageRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            @org.springframework.beans.factory.annotation.Value("${app.center.time-zone:Asia/Ho_Chi_Minh}")
            String centerTimeZone) {
        this.packageRepository = packageRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional
    public SubscriptionResponse createPendingSubscription(Long memberId, CreateSubscriptionRequest request) {
        var member = userRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("User", memberId));
        var membershipPackage = packageRepository.findById(request.membershipPackageId())
                .filter(pkg -> Boolean.TRUE.equals(pkg.getIsActive()) && pkg.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active membership package",
                        request.membershipPackageId()
                ));
        if (membershipPackage.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Paid subscriptions require a positive package price");
        }

        LocalDate today = LocalDate.now(centerZone);
        MemberSubscription subscription = new MemberSubscription();
        subscription.setMember(member);
        subscription.setMembershipPackage(membershipPackage);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        subscription.setStartDate(today);
        subscription.setEndDate(today.plusDays(membershipPackage.getDurationDays() - 1L));
        subscription.setPriceAtPurchase(membershipPackage.getPrice());
        subscription.setDurationDaysAtPurchase(membershipPackage.getDurationDays());
        subscription.setSessionLimitAtPurchase(membershipPackage.getSessionLimit());
        subscription.setRemainingSessions(membershipPackage.getSessionLimit());
        return SubscriptionResponse.from(subscriptionRepository.save(subscription));
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> listForMember(Long memberId) {
        return subscriptionRepository.findByMemberId(memberId).stream()
                .map(SubscriptionResponse::from)
                .toList();
    }
}
