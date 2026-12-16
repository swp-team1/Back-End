package fpt.sportcentermanagement.modules.subscription.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.PaymentMethod;
import fpt.sportcentermanagement.common.enums.PaymentProvider;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.payment.entity.Payment;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.dto.CreateSubscriptionRequest;
import fpt.sportcentermanagement.modules.subscription.dto.SubscriptionResponse;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class MemberSubscriptionService {

    private static final List<SubscriptionStatus> PERIOD_STATUSES =
            List.of(SubscriptionStatus.ACTIVE, SubscriptionStatus.SCHEDULED);

    private final MembershipPackageRepository packageRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final PaymentRepository paymentRepository;
    private final ZoneId centerZone;

    public MemberSubscriptionService(
            MembershipPackageRepository packageRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            NotificationService notificationService,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this(packageRepository, subscriptionRepository, userRepository, notificationService, null, centerTimeZone);
    }

    @Autowired
    public MemberSubscriptionService(
            MembershipPackageRepository packageRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            NotificationService notificationService,
            PaymentRepository paymentRepository,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.packageRepository = packageRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.paymentRepository = paymentRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional
    public SubscriptionResponse createPendingSubscription(Long memberId, CreateSubscriptionRequest request) {
        var member = lockMember(memberId);
        MembershipPackage membershipPackage = getAvailablePackage(request.membershipPackageId());
        return createPendingForMember(member, membershipPackage);
    }

    @Transactional
    public SubscriptionResponse createPendingSubscriptionForMemberByStaff(
            Long memberId, CreateSubscriptionRequest request) {
        User member = lockMember(memberId);
        if (member.getRole() != UserRole.MEMBER) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Target user must have MEMBER role");
        }
        MembershipPackage membershipPackage = getAvailablePackage(request.membershipPackageId());
        return createPendingForMember(member, membershipPackage);
    }

    @Transactional
    public SubscriptionResponse renewSubscription(Long memberId, Long subscriptionId) {
        var member = lockMember(memberId);
        MemberSubscription current = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
        if (!current.getMember().getId().equals(memberId)) {
            throw new ResourceNotFoundException("Subscription", subscriptionId);
        }
        return renewLockedSubscription(member, current);
    }

    @Transactional
    public SubscriptionResponse renewSubscriptionByStaff(Long subscriptionId, Long expectedMemberId) {
        MemberSubscription snapshot = subscriptionRepository.findById(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
        Long memberId = snapshot.getMember().getId();
        if (expectedMemberId != null && !memberId.equals(expectedMemberId)) {
            throw new ResourceNotFoundException("Subscription", subscriptionId);
        }
        User member = lockMember(memberId);
        MemberSubscription current = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
        if (!current.getMember().getId().equals(member.getId())) {
            throw new ResourceNotFoundException("Subscription", subscriptionId);
        }
        return renewLockedSubscription(member, current);
    }

    private SubscriptionResponse renewLockedSubscription(User member, MemberSubscription current) {
        if (current.getStatus() != SubscriptionStatus.ACTIVE
                && current.getStatus() != SubscriptionStatus.SCHEDULED
                && current.getStatus() != SubscriptionStatus.EXPIRED) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Only active, scheduled, or expired subscriptions can be renewed"
            );
        }
        MembershipPackage membershipPackage = getAvailablePackage(current.getMembershipPackage().getId());
        return createPendingForMember(member, membershipPackage);
    }

    @Transactional
    public SubscriptionResponse cancelPendingSubscription(Long actorId, UserRole actorRole, Long subscriptionId) {
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
        if (actorRole == UserRole.MEMBER && !subscription.getMember().getId().equals(actorId)) {
            throw new ResourceNotFoundException("Subscription", subscriptionId);
        }
        if (subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT) {
            throw new BusinessException(HttpStatus.CONFLICT, "Only pending-payment subscriptions can be cancelled");
        }
        if (paymentRepository != null) {
            if (paymentRepository.existsBySubscriptionIdAndStatus(subscriptionId, PaymentStatus.PAID)) {
                throw new BusinessException(HttpStatus.CONFLICT, "Subscription already has a paid payment");
            }
            if (paymentRepository.existsBySubscriptionIdAndStatus(
                    subscriptionId,
                    PaymentStatus.RECONCILIATION_REQUIRED
            )) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "A payment for this subscription requires gateway reconciliation"
                );
            }
            for (Payment payment : paymentRepository.findBySubscriptionId(subscriptionId)) {
                if (payment.getStatus() != PaymentStatus.PENDING) {
                    continue;
                }
                Payment lockedPayment = paymentRepository.findByIdForUpdate(payment.getId()).orElse(payment);
                if (lockedPayment.getStatus() != PaymentStatus.PENDING) {
                    continue;
                }
                if (lockedPayment.getMethod() == PaymentMethod.ONLINE
                        && lockedPayment.getProvider() != PaymentProvider.SEPAY) {
                    lockedPayment.setStatus(PaymentStatus.RECONCILIATION_REQUIRED);
                    lockedPayment.setFailureReason(
                            "Online payment gateway is no longer available; manual reconciliation required"
                    );
                    paymentRepository.save(lockedPayment);
                    throw new BusinessException(
                            HttpStatus.CONFLICT,
                            "A payment for this subscription requires gateway reconciliation"
                    );
                }
                lockedPayment.setStatus(PaymentStatus.FAILED);
                lockedPayment.setCancelledAt(Instant.now());
                lockedPayment.setFailureReason("Subscription cancelled");
                paymentRepository.save(lockedPayment);
            }
        }
        subscription.setStatus(SubscriptionStatus.CANCELLED);
        MemberSubscription saved = subscriptionRepository.save(subscription);
        return SubscriptionResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> listForMemberByStaff(Long memberId) {
        userRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("User", memberId));
        return listForMember(memberId);
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> listForMember(Long memberId) {
        return subscriptionRepository.findByMemberId(memberId).stream()
                .map(SubscriptionResponse::from)
                .toList();
    }

    @Transactional
    public SubscriptionStatus activateAfterSuccessfulPayment(Long subscriptionId, Instant paidAt) {
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
        if (subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT) {
            return subscription.getStatus();
        }

        LocalDate today = LocalDate.now(centerZone);
        if (subscription.getEndDate().isBefore(today)) {
            LocalDate newStartDate = nextStartDate(
                    subscription.getMember().getId(), today, subscription.getPackageTypeAtPurchase());
            setPeriod(subscription, newStartDate);
        }

        SubscriptionStatus newStatus = subscription.getStartDate().isAfter(today)
                ? SubscriptionStatus.SCHEDULED
                : SubscriptionStatus.ACTIVE;
        subscription.setStatus(newStatus);
        subscription.setRemainingSessions(subscription.getSessionLimitAtPurchase());
        subscription.setActivatedAt(paidAt);
        subscriptionRepository.save(subscription);
        return newStatus;
    }

    @Scheduled(
            cron = "${app.subscription.expiry-cron:0 0 1 * * *}",
            zone = "${app.center.time-zone:Asia/Ho_Chi_Minh}"
    )
    @Transactional
    public void processSubscriptionTransitions() {
        processSubscriptionTransitions(LocalDate.now(centerZone));
    }

    @Transactional
    public int processSubscriptionTransitions(LocalDate today) {
        int transitioned = activateScheduledSubscriptions(today);
        transitioned += expireEndedSubscriptions(today);
        return transitioned;
    }

    private int activateScheduledSubscriptions(LocalDate today) {
        int activated = 0;
        for (Long id : subscriptionRepository.findIdsByStatusAndActiveOnDate(
                SubscriptionStatus.SCHEDULED,
                today
        )) {
            MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Subscription", id));
            if (subscription.getStatus() != SubscriptionStatus.SCHEDULED
                    || subscription.getStartDate().isAfter(today)
                    || subscription.getEndDate().isBefore(today)) {
                continue;
            }
            subscription.setStatus(SubscriptionStatus.ACTIVE);
            subscriptionRepository.save(subscription);
            notificationService.create(
                    subscription.getMember().getId(),
                    NotificationType.SUBSCRIPTION_ACTIVATED,
                    "Subscription activated",
                    "Your membership subscription " + subscription.getId() + " is now active."
            );
            activated++;
        }
        return activated;
    }

    private int expireEndedSubscriptions(LocalDate today) {
        int expired = 0;
        for (Long id : subscriptionRepository.findIdsByStatusInAndEndDateBefore(
                PERIOD_STATUSES,
                today
        )) {
            MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Subscription", id));
            if (!PERIOD_STATUSES.contains(subscription.getStatus())
                    || !subscription.getEndDate().isBefore(today)) {
                continue;
            }
            subscription.setStatus(SubscriptionStatus.EXPIRED);
            subscriptionRepository.save(subscription);
            notificationService.create(
                    subscription.getMember().getId(),
                    NotificationType.SUBSCRIPTION_EXPIRED,
                    "Subscription expired",
                    "Your membership subscription " + subscription.getId() + " has expired."
            );
            expired++;
        }
        return expired;
    }

    private SubscriptionResponse createPendingForMember(
            User member,
            MembershipPackage membershipPackage) {
        PackageType packageType = membershipPackage.getPackageType() != null
                ? membershipPackage.getPackageType()
                : PackageType.GROUP_CLASS;
        if (subscriptionRepository.existsByMemberIdAndStatus(
                member.getId(), SubscriptionStatus.PENDING_PAYMENT)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "A subscription is already awaiting payment"
            );
        }
        if (membershipPackage.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Paid subscriptions require a positive package price");
        }

        LocalDate startDate = nextStartDate(member.getId(), LocalDate.now(centerZone), packageType);
        MemberSubscription subscription = new MemberSubscription();
        subscription.setMember(member);
        subscription.setMembershipPackage(membershipPackage);
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        subscription.setPriceAtPurchase(membershipPackage.getPrice());
        subscription.setDurationDaysAtPurchase(membershipPackage.getDurationDays());
        subscription.setSessionLimitAtPurchase(membershipPackage.getSessionLimit());
        subscription.setRemainingSessions(membershipPackage.getSessionLimit());
        subscription.setPackageTypeAtPurchase(packageType);
        subscription.setSessionDurationMinutesAtPurchase(
                packageType == PackageType.PERSONAL_TRAINING ? membershipPackage.getSessionDurationMinutes() : null);
        setPeriod(subscription, startDate);
        return SubscriptionResponse.from(subscriptionRepository.save(subscription));
    }

    private LocalDate nextStartDate(Long memberId, LocalDate today, PackageType packageType) {
        if (packageType == PackageType.PERSONAL_TRAINING) {
            return today;
        }
        return subscriptionRepository.findByMemberIdAndStatusIn(memberId, PERIOD_STATUSES).stream()
                .filter(s -> s.getPackageTypeAtPurchase() == PackageType.GROUP_CLASS)
                .map(MemberSubscription::getEndDate)
                .filter(endDate -> !endDate.isBefore(today))
                .max(LocalDate::compareTo)
                .map(endDate -> endDate.plusDays(1))
                .orElse(today);
    }

    private void setPeriod(MemberSubscription subscription, LocalDate startDate) {
        subscription.setStartDate(startDate);
        subscription.setEndDate(startDate.plusDays(subscription.getDurationDaysAtPurchase() - 1L));
    }

    private MembershipPackage getAvailablePackage(Long packageId) {
        return packageRepository.findByIdAndDeletedAtIsNull(packageId)
                .filter(membershipPackage -> Boolean.TRUE.equals(membershipPackage.getIsActive()))
                .orElseThrow(() -> new ResourceNotFoundException("Active membership package", packageId));
    }

    private User lockMember(Long memberId) {
        return userRepository.findByIdForUpdateAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("User", memberId));
    }
}
