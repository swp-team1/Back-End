package fpt.sportcentermanagement.modules.pt.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityRequest;
import fpt.sportcentermanagement.modules.pt.entity.CoachAvailability;
import fpt.sportcentermanagement.modules.pt.entity.PtBooking;
import fpt.sportcentermanagement.modules.pt.repository.CoachAvailabilityRepository;
import fpt.sportcentermanagement.modules.pt.repository.PtBookingRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.CoachProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PtAvailabilityServiceTest {

    private final CoachAvailabilityRepository availabilityRepository = mock(CoachAvailabilityRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final CoachProfileRepository coachProfileRepository = mock(CoachProfileRepository.class);
    private final ClassSessionRepository classSessionRepository = mock(ClassSessionRepository.class);
    private final PtBookingRepository ptBookingRepository = mock(PtBookingRepository.class);
    private final MemberSubscriptionRepository subscriptionRepository = mock(MemberSubscriptionRepository.class);

    private final PtAvailabilityService service = new PtAvailabilityService(
            availabilityRepository,
            userRepository,
            coachProfileRepository,
            classSessionRepository,
            ptBookingRepository,
            subscriptionRepository,
            "Asia/Ho_Chi_Minh"
    );

    @Test
    void rejectsNon15MinuteAlignedAvailability() {
        User coach = coach(1L);
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(coach));

        assertThatThrownBy(() -> service.create(
                1L,
                UserRole.COACH,
                new AvailabilityRequest(null, LocalDate.now().plusDays(2), LocalTime.of(9, 10), LocalTime.of(11, 0))
        ))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("15-minute");
    }

    @Test
    void computesFree15MinuteSlotsExcludingClassAndPtConflicts() {
        LocalDate date = LocalDate.now().plusDays(3);
        User coach = coach(1L);
        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(coach));

        MemberSubscription sub = new MemberSubscription();
        sub.setId(50L);
        sub.setPackageTypeAtPurchase(PackageType.PERSONAL_TRAINING);
        sub.setSessionDurationMinutesAtPurchase(60);
        User member = new User();
        member.setId(8L);
        sub.setMember(member);
        when(subscriptionRepository.findById(50L)).thenReturn(Optional.of(sub));

        CoachAvailability window = new CoachAvailability();
        window.setCoach(coach);
        window.setAvailableDate(date);
        window.setStartTime(LocalTime.of(9, 0));
        window.setEndTime(LocalTime.of(12, 0));
        when(availabilityRepository.findByCoachIdAndAvailableDateAndDeletedAtIsNullOrderByStartTimeAsc(1L, date))
                .thenReturn(List.of(window));

        ClassSession groupSession = new ClassSession();
        groupSession.setStartTime(LocalTime.of(9, 0));
        groupSession.setEndTime(LocalTime.of(10, 0));
        when(classSessionRepository.findActiveByCoachAndDate(1L, date, ClassSessionStatus.CANCELLED))
                .thenReturn(List.of(groupSession));

        PtBooking existingPt = new PtBooking();
        existingPt.setStartTime(LocalTime.of(11, 0));
        existingPt.setEndTime(LocalTime.of(12, 0));
        when(ptBookingRepository.findActiveByCoachAndDate(1L, date, PtBookingStatus.CANCELLED))
                .thenReturn(List.of(existingPt));

        var slots = service.findSlots(8L, UserRole.MEMBER, 1L, date, 50L, null);

        assertThat(slots).hasSize(1);
        assertThat(slots.get(0).startTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(slots.get(0).endTime()).isEqualTo(LocalTime.of(11, 0));
    }

    @Test
    void rejectsDeletingAvailabilityWhenConfirmedPtExists() {
        User coach = coach(1L);
        LocalDate date = LocalDate.now().plusDays(3);
        CoachAvailability window = new CoachAvailability();
        window.setId(15L);
        window.setCoach(coach);
        window.setAvailableDate(date);
        window.setStartTime(LocalTime.of(9, 0));
        window.setEndTime(LocalTime.of(12, 0));
        when(availabilityRepository.findByIdAndDeletedAtIsNull(15L)).thenReturn(Optional.of(window));
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(coach));
        when(ptBookingRepository.existsConfirmedCoachBookingWithin(
                1L, date, LocalTime.of(9, 0), LocalTime.of(12, 0), PtBookingStatus.CONFIRMED))
                .thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L, UserRole.COACH, 15L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("confirmed PT");
    }

    @Test
    void rejectsAvailabilityWindowEndingInThePastToday() {
        User coach = coach(1L);
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(1L)).thenReturn(Optional.of(coach));
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        LocalTime now = LocalTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        if (now.getHour() >= 1) {
            assertThatThrownBy(() -> service.create(
                    1L,
                    UserRole.COACH,
                    new AvailabilityRequest(null, today, LocalTime.of(0, 0), LocalTime.of(0, 15))
            ))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("past");
        }
    }

    private User coach(Long id) {
        User u = new User();
        u.setId(id);
        u.setFullName("Coach PT");
        u.setRole(UserRole.COACH);
        u.setAccountStatus(AccountStatus.ACTIVE);
        return u;
    }
}
