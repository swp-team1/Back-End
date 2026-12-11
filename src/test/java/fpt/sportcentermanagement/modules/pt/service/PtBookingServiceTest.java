package fpt.sportcentermanagement.modules.pt.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.common.enums.PtCreditStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.pt.dto.PtBookingRequest;
import fpt.sportcentermanagement.modules.pt.entity.PtBooking;
import fpt.sportcentermanagement.modules.pt.repository.PtBookingRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PtBookingServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final PtBookingRepository bookingRepository = mock(PtBookingRepository.class);
    private final MemberSubscriptionRepository subscriptionRepository = mock(MemberSubscriptionRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ClassSessionRepository classSessionRepository = mock(ClassSessionRepository.class);
    private final ClassBookingRepository classBookingRepository = mock(ClassBookingRepository.class);
    private final PtAvailabilityService availabilityService = mock(PtAvailabilityService.class);
    private final NotificationService notificationService = mock(NotificationService.class);

    private final PtBookingService service = new PtBookingService(
            bookingRepository,
            subscriptionRepository,
            userRepository,
            classSessionRepository,
            classBookingRepository,
            availabilityService,
            notificationService,
            ZONE.getId(),
            12L
    );

    @Test
    void enforcesMember12HourCancelRuleAndAllowsCoachCancelAnytimeWithNotification() {
        User member = user(10L, UserRole.MEMBER);
        User coach = user(20L, UserRole.COACH);
        MemberSubscription sub = ptSubscription(30L, member);
        sub.setRemainingSessions(2);

        LocalDateTime soon = LocalDateTime.now(ZONE).plusHours(5);
        PtBooking booking = new PtBooking();
        booking.setId(99L);
        booking.setMember(member);
        booking.setCoach(coach);
        booking.setSubscription(sub);
        booking.setBookingDate(soon.toLocalDate());
        booking.setStartTime(soon.toLocalTime().withSecond(0).withNano(0));
        booking.setEndTime(booking.getStartTime().plusMinutes(60));
        booking.setStatus(PtBookingStatus.CONFIRMED);
        booking.setCreditStatus(PtCreditStatus.DEDUCTED);

        when(bookingRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(booking));
        when(subscriptionRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(sub));
        when(userRepository.findByIdAndDeletedAtIsNull(20L)).thenReturn(Optional.of(coach));
        when(bookingRepository.save(any(PtBooking.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.cancel(10L, UserRole.MEMBER, 99L, "Late"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("12h");
        assertThat(sub.getRemainingSessions()).isEqualTo(2);

        var coachCancelled = service.cancel(20L, UserRole.COACH, 99L, "Coach sick");
        assertThat(coachCancelled.status()).isEqualTo(PtBookingStatus.CANCELLED);
        assertThat(coachCancelled.creditStatus()).isEqualTo(PtCreditStatus.REFUNDED);
        assertThat(sub.getRemainingSessions()).isEqualTo(3);
        verify(notificationService).create(eq(10L), eq(NotificationType.PT_BOOKING_CANCELLED), any(), any());
    }

    @Test
    void noShowForfeitsCreditAndCreateRejectsGroupSubscription() {
        User member = user(10L, UserRole.MEMBER);
        User coach = user(20L, UserRole.COACH);
        MemberSubscription groupSub = ptSubscription(31L, member);
        groupSub.setPackageTypeAtPurchase(PackageType.GROUP_CLASS);

        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(10L)).thenReturn(Optional.of(member));
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(20L)).thenReturn(Optional.of(coach));
        when(subscriptionRepository.findByIdForUpdate(31L)).thenReturn(Optional.of(groupSub));

        assertThatThrownBy(() -> service.createForMember(10L,
                new PtBookingRequest(20L, 31L, LocalDate.now(ZONE).plusDays(2), LocalTime.of(10, 0), null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not a personal training");

        LocalDateTime past = LocalDateTime.now(ZONE).minusHours(2);
        PtBooking pastBooking = new PtBooking();
        pastBooking.setId(88L);
        pastBooking.setMember(member);
        pastBooking.setCoach(coach);
        pastBooking.setSubscription(groupSub);
        pastBooking.setBookingDate(past.toLocalDate());
        pastBooking.setStartTime(past.toLocalTime().withSecond(0).withNano(0));
        pastBooking.setEndTime(pastBooking.getStartTime().plusMinutes(60));
        pastBooking.setStatus(PtBookingStatus.CONFIRMED);
        pastBooking.setCreditStatus(PtCreditStatus.DEDUCTED);

        when(bookingRepository.findByIdForUpdate(88L)).thenReturn(Optional.of(pastBooking));
        when(bookingRepository.save(any(PtBooking.class))).thenAnswer(inv -> inv.getArgument(0));

        var noShow = service.updateStatus(20L, UserRole.COACH, 88L, PtBookingStatus.NO_SHOW, "Absent");
        assertThat(noShow.status()).isEqualTo(PtBookingStatus.NO_SHOW);
        assertThat(noShow.creditStatus()).isEqualTo(PtCreditStatus.FORFEITED);
    }

    @Test
    void managerCannotCancelPtBookingAfterSessionEnded() {
        User member = user(10L, UserRole.MEMBER);
        User coach = user(20L, UserRole.COACH);
        MemberSubscription sub = ptSubscription(32L, member);
        PtBooking booking = new PtBooking();
        booking.setId(89L);
        booking.setMember(member);
        booking.setCoach(coach);
        booking.setSubscription(sub);
        booking.setBookingDate(LocalDate.now(ZONE).minusDays(1));
        booking.setStartTime(LocalTime.of(10, 0));
        booking.setEndTime(LocalTime.of(11, 0));
        booking.setStatus(PtBookingStatus.CONFIRMED);
        booking.setCreditStatus(PtCreditStatus.DEDUCTED);
        when(bookingRepository.findByIdForUpdate(89L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.cancel(1L, UserRole.MANAGER, 89L, "Late cancellation"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("after it has ended");

        verify(subscriptionRepository, org.mockito.Mockito.never()).findByIdForUpdate(32L);
        verify(bookingRepository, org.mockito.Mockito.never()).save(any(PtBooking.class));
    }

    private User user(Long id, UserRole role) {
        User u = new User();
        u.setId(id);
        u.setFullName(role.name());
        u.setRole(role);
        u.setAccountStatus(AccountStatus.ACTIVE);
        return u;
    }

    private MemberSubscription ptSubscription(Long id, User member) {
        MemberSubscription sub = new MemberSubscription();
        sub.setId(id);
        sub.setMember(member);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setPackageTypeAtPurchase(PackageType.PERSONAL_TRAINING);
        sub.setSessionDurationMinutesAtPurchase(60);
        sub.setSessionLimitAtPurchase(5);
        sub.setRemainingSessions(5);
        sub.setStartDate(LocalDate.now(ZONE));
        sub.setEndDate(LocalDate.now(ZONE).plusDays(30));
        return sub;
    }
}
