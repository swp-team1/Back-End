package fpt.sportcentermanagement.modules.subscription.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.subscription.dto.CreateSubscriptionRequest;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MemberSubscriptionServiceTest {

    private static final ZoneId CENTER_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final MembershipPackageRepository packageRepository = mock(MembershipPackageRepository.class);
    private final MemberSubscriptionRepository subscriptionRepository = mock(MemberSubscriptionRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final MemberSubscriptionService service = new MemberSubscriptionService(
            packageRepository,
            subscriptionRepository,
            userRepository,
            notificationService,
            CENTER_ZONE.getId()
    );

    @Test
    void purchaseStartsAfterCurrentSubscriptionAndSnapshotsPackageTerms() {
        LocalDate today = LocalDate.now(CENTER_ZONE);
        User member = user(8L);
        MembershipPackage membershipPackage = membershipPackage(4L);
        MemberSubscription current = activeSubscription(21L, member, today.plusDays(9));
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(8L)).thenReturn(Optional.of(member));
        when(packageRepository.findByIdAndDeletedAtIsNull(4L)).thenReturn(Optional.of(membershipPackage));
        when(subscriptionRepository.existsByMemberIdAndStatusAndPackageTypeAtPurchase(
                8L, SubscriptionStatus.PENDING_PAYMENT, PackageType.GROUP_CLASS))
                .thenReturn(false);
        when(subscriptionRepository.findByMemberIdAndStatusIn(eq(8L), any())).thenReturn(List.of(current));
        when(subscriptionRepository.save(any(MemberSubscription.class))).thenAnswer(invocation -> {
            MemberSubscription subscription = invocation.getArgument(0);
            subscription.setId(22L);
            return subscription;
        });

        var response = service.createPendingSubscription(8L, new CreateSubscriptionRequest(4L));

        assertThat(response.status()).isEqualTo(SubscriptionStatus.PENDING_PAYMENT);
        assertThat(response.startDate()).isEqualTo(today.plusDays(10));
        assertThat(response.endDate()).isEqualTo(today.plusDays(39));
        assertThat(response.price()).isEqualByComparingTo("120000");
    }

    @Test
    void renewalCreatesNewPeriodAfterExistingTerm() {
        LocalDate today = LocalDate.now(CENTER_ZONE);
        User member = user(8L);
        MembershipPackage membershipPackage = membershipPackage(4L);
        MemberSubscription current = activeSubscription(21L, member, today.plusDays(14));
        current.setMembershipPackage(membershipPackage);
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(8L)).thenReturn(Optional.of(member));
        when(subscriptionRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(current));
        when(packageRepository.findByIdAndDeletedAtIsNull(4L)).thenReturn(Optional.of(membershipPackage));
        when(subscriptionRepository.existsByMemberIdAndStatusAndPackageTypeAtPurchase(
                8L, SubscriptionStatus.PENDING_PAYMENT, PackageType.GROUP_CLASS))
                .thenReturn(false);
        when(subscriptionRepository.findByMemberIdAndStatusIn(eq(8L), any())).thenReturn(List.of(current));
        when(subscriptionRepository.save(any(MemberSubscription.class))).thenAnswer(invocation -> {
            MemberSubscription subscription = invocation.getArgument(0);
            subscription.setId(22L);
            return subscription;
        });

        var response = service.renewSubscription(8L, 21L);

        assertThat(response.membershipPackageId()).isEqualTo(4L);
        assertThat(response.startDate()).isEqualTo(today.plusDays(15));
        assertThat(response.endDate()).isEqualTo(today.plusDays(44));
    }

    @Test
    void successfulPaymentSchedulesRenewalWithoutStartingItEarly() {
        LocalDate today = LocalDate.now(CENTER_ZONE);
        MemberSubscription pending = new MemberSubscription();
        pending.setId(22L);
        pending.setMember(user(8L));
        pending.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        pending.setStartDate(today.plusDays(5));
        pending.setEndDate(today.plusDays(34));
        pending.setDurationDaysAtPurchase(30);
        pending.setSessionLimitAtPurchase(8);
        when(subscriptionRepository.findByIdForUpdate(22L)).thenReturn(Optional.of(pending));
        when(subscriptionRepository.save(pending)).thenReturn(pending);

        SubscriptionStatus status = service.activateAfterSuccessfulPayment(22L, Instant.now());

        assertThat(status).isEqualTo(SubscriptionStatus.SCHEDULED);
        assertThat(pending.getStartDate()).isEqualTo(today.plusDays(5));
        assertThat(pending.getRemainingSessions()).isEqualTo(8);
        assertThat(pending.getActivatedAt()).isNotNull();
    }

    @Test
    void scheduledActivationAndExpirationAreIdempotentTransitions() {
        LocalDate today = LocalDate.now(CENTER_ZONE);
        MemberSubscription scheduled = new MemberSubscription();
        scheduled.setId(22L);
        scheduled.setMember(user(8L));
        scheduled.setStatus(SubscriptionStatus.SCHEDULED);
        scheduled.setStartDate(today);
        scheduled.setEndDate(today.plusDays(29));
        MemberSubscription active = new MemberSubscription();
        active.setId(23L);
        active.setMember(user(9L));
        active.setStatus(SubscriptionStatus.ACTIVE);
        active.setStartDate(today.minusDays(30));
        active.setEndDate(today.minusDays(1));
        when(subscriptionRepository.findIdsByStatusAndActiveOnDate(SubscriptionStatus.SCHEDULED, today))
                .thenReturn(List.of(22L));
        when(subscriptionRepository.findIdsByStatusInAndEndDateBefore(
                List.of(SubscriptionStatus.ACTIVE, SubscriptionStatus.SCHEDULED),
                today
        ))
                .thenReturn(List.of(23L));
        when(subscriptionRepository.findByIdForUpdate(22L)).thenReturn(Optional.of(scheduled));
        when(subscriptionRepository.findByIdForUpdate(23L)).thenReturn(Optional.of(active));
        when(subscriptionRepository.save(any(MemberSubscription.class))).thenAnswer(invocation -> invocation.getArgument(0));

        int transitions = service.processSubscriptionTransitions(today);

        assertThat(transitions).isEqualTo(2);
        assertThat(scheduled.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(active.getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(service.processSubscriptionTransitions(today)).isZero();
        verify(notificationService).create(
                eq(8L),
                eq(NotificationType.SUBSCRIPTION_ACTIVATED),
                any(),
                any()
        );
        verify(notificationService).create(
                eq(9L),
                eq(NotificationType.SUBSCRIPTION_EXPIRED),
                any(),
                any()
        );
        verify(notificationService, times(2)).create(any(), any(), any(), any());
    }

    @Test
    void ptPackageStartsTodayInParallelWithGroupClassAndSnapshotsDuration() {
        LocalDate today = LocalDate.now(CENTER_ZONE);
        User member = user(8L);
        MembershipPackage ptPkg = membershipPackage(9L);
        ptPkg.setPackageType(PackageType.PERSONAL_TRAINING);
        ptPkg.setSessionDurationMinutes(45);

        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(8L)).thenReturn(Optional.of(member));
        when(packageRepository.findByIdAndDeletedAtIsNull(9L)).thenReturn(Optional.of(ptPkg));
        when(subscriptionRepository.existsByMemberIdAndStatusAndPackageTypeAtPurchase(
                8L, SubscriptionStatus.PENDING_PAYMENT, PackageType.PERSONAL_TRAINING))
                .thenReturn(false);
        when(subscriptionRepository.save(any(MemberSubscription.class))).thenAnswer(inv -> {
            MemberSubscription sub = inv.getArgument(0);
            sub.setId(30L);
            return sub;
        });

        var response = service.createPendingSubscription(8L, new CreateSubscriptionRequest(9L));

        assertThat(response.startDate()).isEqualTo(today);
        assertThat(response.packageType()).isEqualTo(PackageType.PERSONAL_TRAINING);
        assertThat(response.sessionDurationMinutes()).isEqualTo(45);
    }

    private User user(Long id) {
        User user = new User();
        user.setId(id);
        user.setFullName("Test member");
        return user;
    }

    private MembershipPackage membershipPackage(Long id) {
        MembershipPackage membershipPackage = new MembershipPackage();
        membershipPackage.setId(id);
        membershipPackage.setName("Gold");
        membershipPackage.setPrice(new BigDecimal("120000"));
        membershipPackage.setDurationDays(30);
        membershipPackage.setSessionLimit(8);
        membershipPackage.setIsActive(true);
        return membershipPackage;
    }

    private MemberSubscription activeSubscription(Long id, User member, LocalDate endDate) {
        MemberSubscription subscription = new MemberSubscription();
        subscription.setId(id);
        subscription.setMember(member);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setStartDate(endDate.minusDays(29));
        subscription.setEndDate(endDate);
        return subscription;
    }
}
