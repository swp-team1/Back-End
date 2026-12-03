package fpt.sportcentermanagement.modules.subscription.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.PaymentStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import fpt.sportcentermanagement.modules.payment.repository.PaymentRepository;
import fpt.sportcentermanagement.modules.subscription.dto.MemberSubscriptionResponse;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberSubscriptionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T00:00:00Z");

    @Mock
    private MemberSubscriptionRepository memberSubscriptionRepository;

    @Mock
    private MembershipPackageRepository membershipPackageRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PaymentRepository paymentRepository;

    private MemberSubscriptionService memberSubscriptionService;

    @BeforeEach
    void setUp() {
        memberSubscriptionService = new MemberSubscriptionService(
                memberSubscriptionRepository,
                membershipPackageRepository,
                userRepository,
                paymentRepository,
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void purchaseCreatesPendingSubscriptionAndSnapshotsPackageTerms() {
        User member = activeMember();
        MembershipPackage membershipPackage = activePackage();
        when(userRepository.findById(7L)).thenReturn(Optional.of(member));
        when(membershipPackageRepository.findById(4L)).thenReturn(Optional.of(membershipPackage));
        when(memberSubscriptionRepository.save(any(MemberSubscription.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MemberSubscriptionResponse response =
                memberSubscriptionService.createPendingSubscription(7L, 4L);

        assertEquals(SubscriptionStatus.PENDING_PAYMENT, response.status());
        assertEquals(new BigDecimal("49.99"), response.priceAtPurchase());
        assertEquals(12, response.remainingSessions());
        assertEquals(LocalDate.of(2026, 12, 2), response.startDate());
        assertEquals(LocalDate.of(2026, 12, 31), response.endDate());
        verify(paymentRepository, never())
                .existsBySubscriptionIdAndStatus(any(), any());
    }

    @Test
    void activationRequiresPaidPayment() {
        MemberSubscription subscription = pendingSubscription();
        when(memberSubscriptionRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.sumAmountBySubscriptionIdAndStatus(15L, PaymentStatus.PAID))
                .thenReturn(BigDecimal.ZERO);

        assertThrows(
                BusinessException.class,
                () -> memberSubscriptionService.activateAfterSuccessfulPayment(15L)
        );

        assertEquals(SubscriptionStatus.PENDING_PAYMENT, subscription.getStatus());
        verify(memberSubscriptionRepository, never())
                .findByMemberIdAndStatus(7L, SubscriptionStatus.ACTIVE);
    }

    @Test
    void paidSubscriptionStartsAfterPaymentAndReceivesUsageDates() {
        MemberSubscription subscription = pendingSubscription();
        when(memberSubscriptionRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.sumAmountBySubscriptionIdAndStatus(15L, PaymentStatus.PAID))
                .thenReturn(new BigDecimal("49.99"));
        when(userRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(activeMember()));
        when(memberSubscriptionRepository.findByMemberIdAndStatus(7L, SubscriptionStatus.ACTIVE))
                .thenReturn(List.of());

        MemberSubscriptionResponse response =
                memberSubscriptionService.activateAfterSuccessfulPayment(15L);

        assertEquals(SubscriptionStatus.ACTIVE, response.status());
        assertEquals(LocalDate.of(2026, 12, 2), response.startDate());
        assertEquals(LocalDate.of(2026, 12, 31), response.endDate());
        assertEquals(NOW, subscription.getActivatedAt());
    }

    @Test
    void underpaidSubscriptionCannotBeActivated() {
        MemberSubscription subscription = pendingSubscription();
        when(memberSubscriptionRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(subscription));
        when(paymentRepository.sumAmountBySubscriptionIdAndStatus(15L, PaymentStatus.PAID))
                .thenReturn(new BigDecimal("20.00"));

        assertThrows(
                BusinessException.class,
                () -> memberSubscriptionService.activateAfterSuccessfulPayment(15L)
        );

        assertEquals(SubscriptionStatus.PENDING_PAYMENT, subscription.getStatus());
        verify(userRepository, never()).findByIdForUpdate(7L);
    }

    @Test
    void expiryJobMarksSubscriptionsPastTheirEndDateAsExpired() {
        MemberSubscription subscription = pendingSubscription();
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setEndDate(LocalDate.of(2026, 12, 1));
        when(memberSubscriptionRepository.findByStatusAndEndDateBefore(
                SubscriptionStatus.ACTIVE,
                LocalDate.of(2026, 12, 2)
        )).thenReturn(List.of(subscription));

        memberSubscriptionService.expireSubscriptions();

        assertEquals(SubscriptionStatus.EXPIRED, subscription.getStatus());
    }

    private User activeMember() {
        User member = new User();
        member.setId(7L);
        member.setRole(UserRole.MEMBER);
        member.setAccountStatus(AccountStatus.ACTIVE);
        return member;
    }

    private MembershipPackage activePackage() {
        MembershipPackage membershipPackage = new MembershipPackage();
        membershipPackage.setId(4L);
        membershipPackage.setName("Monthly");
        membershipPackage.setPrice(new BigDecimal("49.99"));
        membershipPackage.setDurationDays(30);
        membershipPackage.setSessionLimit(12);
        membershipPackage.setIsActive(true);
        return membershipPackage;
    }

    private MemberSubscription pendingSubscription() {
        MemberSubscription subscription = new MemberSubscription();
        subscription.setId(15L);
        subscription.setMember(activeMember());
        subscription.setMembershipPackage(activePackage());
        subscription.setStatus(SubscriptionStatus.PENDING_PAYMENT);
        subscription.setDurationDaysAtPurchase(30);
        subscription.setPriceAtPurchase(new BigDecimal("49.99"));
        return subscription;
    }
}
