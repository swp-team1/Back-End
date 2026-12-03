package fpt.sportcentermanagement.modules.subscription.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.dto.MemberSubscriptionResponse;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service
public class MemberSubscriptionService {

    private final MemberSubscriptionRepository memberSubscriptionRepository;
    private final MembershipPackageRepository membershipPackageRepository;
    private final UserRepository userRepository;
    private final PaymentRepository paymentRepository;
    private final Clock clock;

    public MemberSubscriptionService(
            MemberSubscriptionRepository memberSubscriptionRepository,
            MembershipPackageRepository membershipPackageRepository,
            UserRepository userRepository,
            PaymentRepository paymentRepository,
            Clock clock) {
        this.memberSubscriptionRepository = memberSubscriptionRepository;
        this.membershipPackageRepository = membershipPackageRepository;
        this.userRepository = userRepository;
        this.paymentRepository = paymentRepository;
        this.clock = clock;
    }

    @Transactional
    public MemberSubscriptionResponse createPendingSubscription(Long memberId, Long packageId) {
        User member = userRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("User", memberId));
        if (member.getRole() != UserRole.MEMBER || member.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "An active member account is required");
        }

        MembershipPackage membershipPackage = membershipPackageRepository.findById(packageId)
                .orElseThrow(() -> new ResourceNotFoundException("Membership package", packageId));
        if (!Boolean.TRUE.equals(membershipPackage.getIsActive())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Membership package is not available");
        }

        MemberSubscription subscription = new MemberSubscription();
        subscription.setMember(member);
        subscription.setMembershipPackage(membershipPackage);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        LocalDate plannedStartDate = LocalDate.now(clock);
        subscription.setStartDate(plannedStartDate);
        subscription.setEndDate(plannedStartDate.plusDays(membershipPackage.getDurationDays() - 1L));
        subscription.setPriceAtPurchase(membershipPackage.getPrice());
        subscription.setDurationDaysAtPurchase(membershipPackage.getDurationDays());
        subscription.setSessionLimitAtPurchase(membershipPackage.getSessionLimit());
        subscription.setRemainingSessions(membershipPackage.getSessionLimit());

        return toResponse(memberSubscriptionRepository.save(subscription));
    }

    @Transactional(readOnly = true)
    public List<MemberSubscriptionResponse> getSubscriptionsForMember(Long memberId) {
        User member = userRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Member", memberId));
        if (member.getRole() != UserRole.MEMBER) {
            throw new ResourceNotFoundException("Member", memberId);
        }
        return memberSubscriptionRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public MemberSubscriptionResponse activateAfterSuccessfulPayment(Long subscriptionId) {
        MemberSubscription subscription = memberSubscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));

        if (subscription.getStatus() == SubscriptionStatus.ACTIVE) {
            return toResponse(subscription);
        }
        if (subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not awaiting payment");
        }
        BigDecimal paidAmount = paymentRepository.sumAmountBySubscriptionIdAndStatus(
                subscriptionId,
                PaymentStatus.PAID
        );
        if (paidAmount == null || paidAmount.compareTo(subscription.getPriceAtPurchase()) != 0) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Paid payments must exactly match the subscription price before activation"
            );
        }

        User member = userRepository.findByIdForUpdate(subscription.getMember().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Member", subscription.getMember().getId()));
        LocalDate today = LocalDate.now(clock);
        LocalDate startDate = memberSubscriptionRepository
                .findByMemberIdAndStatus(member.getId(), SubscriptionStatus.ACTIVE).stream()
                .map(MemberSubscription::getEndDate)
                .filter(Objects::nonNull)
                .filter(endDate -> !endDate.isBefore(today))
                .max(Comparator.naturalOrder())
                .map(endDate -> endDate.plusDays(1))
                .orElse(today);

        subscription.setStartDate(startDate);
        subscription.setEndDate(startDate.plusDays(subscription.getDurationDaysAtPurchase() - 1L));
        subscription.setActivatedAt(Instant.now(clock));
        subscription.setStatus(SubscriptionStatus.ACTIVE);

        return toResponse(subscription);
    }

    @Scheduled(cron = "${app.subscription.expiry-cron:0 0 1 * * *}", zone = "UTC")
    @Transactional
    public void expireSubscriptions() {
        List<MemberSubscription> expiredSubscriptions =
                memberSubscriptionRepository.findByStatusAndEndDateBefore(
                        SubscriptionStatus.ACTIVE,
                        LocalDate.now(clock)
                );
        expiredSubscriptions.forEach(subscription -> subscription.setStatus(SubscriptionStatus.EXPIRED));
    }

    private MemberSubscriptionResponse toResponse(MemberSubscription subscription) {
        return new MemberSubscriptionResponse(
                subscription.getId(),
                subscription.getMember().getId(),
                subscription.getMembershipPackage().getId(),
                subscription.getStatus(),
                subscription.getStartDate(),
                subscription.getEndDate(),
                subscription.getRemainingSessions(),
                subscription.getPriceAtPurchase()
        );
    }
}
