package fpt.sportcentermanagement.modules.booking.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.booking.dto.CancelBookingRequest;
import fpt.sportcentermanagement.modules.booking.dto.ClassBookingResponse;
import fpt.sportcentermanagement.modules.booking.dto.CreateBookingRequest;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClassBookingServiceTest {

    private static final Instant CLASS_START = Instant.parse("2026-03-01T22:00:00Z");

    @Mock
    private ClassBookingRepository classBookingRepository;

    @Mock
    private ClassSessionRepository classSessionRepository;

    @Mock
    private MemberSubscriptionRepository subscriptionRepository;

    @Mock
    private UserRepository userRepository;

    private User member;
    private MemberSubscription subscription;
    private ClassSession session;

    @BeforeEach
    void setUp() {
        member = new User();
        member.setId(7L);
        member.setRole(UserRole.MEMBER);
        member.setAccountStatus(AccountStatus.ACTIVE);

        subscription = new MemberSubscription();
        subscription.setId(15L);
        subscription.setMember(member);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setStartDate(LocalDate.of(2026, 1, 1));
        subscription.setEndDate(LocalDate.of(2026, 12, 31));
        subscription.setRemainingSessions(4);
        subscription.setSessionLimitAtPurchase(10);

        SportClass sportClass = new SportClass();
        sportClass.setMaxCapacity(5);
        session = new ClassSession();
        session.setId(99L);
        session.setSportClass(sportClass);
        session.setSessionDate(LocalDate.of(2026, 3, 1));
        session.setStartTime(LocalTime.of(22, 0));
        session.setEndTime(LocalTime.of(23, 0));
        session.setStatus(ClassSessionStatus.SCHEDULED);
        session.setCurrentBookings(0);
    }

    @Test
    void bookingDeductsOneCreditAndIncrementsSessionBookings() {
        ClassBookingService service = service(Instant.parse("2026-03-01T09:00:00Z"));
        when(userRepository.findById(7L)).thenReturn(Optional.of(member));
        when(classSessionRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(session));
        when(subscriptionRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(subscription));
        when(classBookingRepository.findByClassSessionIdAndMemberId(99L, 7L)).thenReturn(Optional.empty());
        when(classBookingRepository.save(any(ClassBooking.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ClassBookingResponse response = service.bookForMember(
                7L,
                7L,
                new CreateBookingRequest(99L, 15L)
        );

        assertEquals(BookingStatus.CONFIRMED, response.status());
        assertEquals(BookingCreditStatus.DEDUCTED, response.creditStatus());
        assertEquals(3, subscription.getRemainingSessions());
        assertEquals(1, session.getCurrentBookings());
    }

    @Test
    void cancellationAtTwelveHourCutoffRefundsCredit() {
        ClassBooking booking = confirmedBooking();
        ClassBookingService service = service(CLASS_START.minusSeconds(12 * 60 * 60));
        mockCancellation(booking);

        ClassBookingResponse response = service.cancelMemberBooking(
                7L,
                33L,
                new CancelBookingRequest("Member request")
        );

        assertEquals(BookingStatus.CANCELLED, response.status());
        assertEquals(BookingCreditStatus.REFUNDED, response.creditStatus());
        assertEquals(5, subscription.getRemainingSessions());
    }

    @Test
    void cancellationInsideTwelveHoursDoesNotRefundCredit() {
        ClassBooking booking = confirmedBooking();
        ClassBookingService service = service(CLASS_START.minusSeconds(12 * 60 * 60).plusSeconds(1));
        mockCancellation(booking);

        ClassBookingResponse response = service.cancelMemberBooking(
                7L,
                33L,
                new CancelBookingRequest("Late cancellation")
        );

        assertEquals(BookingStatus.CANCELLED, response.status());
        assertEquals(BookingCreditStatus.DEDUCTED, response.creditStatus());
        assertEquals(4, subscription.getRemainingSessions());
        verify(classBookingRepository).countByClassSessionIdAndStatus(99L, BookingStatus.CONFIRMED);
    }

    @Test
    void centerCancellationRefundsCreditRegardlessOfNotice() {
        ClassBooking booking = confirmedBooking();
        ClassBookingService service = service(CLASS_START.minusSeconds(60));
        User manager = new User();
        manager.setRole(UserRole.CENTER_MANAGER);
        manager.setAccountStatus(AccountStatus.ACTIVE);
        when(classBookingRepository.findByClassSessionIdAndStatus(99L, BookingStatus.CONFIRMED))
                .thenReturn(List.of(booking));
        when(subscriptionRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(subscription));

        service.cancelForCenterCancellation(session, manager);

        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertEquals(BookingCreditStatus.REFUNDED, booking.getCreditStatus());
        assertEquals(5, subscription.getRemainingSessions());
    }

    private ClassBookingService service(Instant now) {
        return new ClassBookingService(
                classBookingRepository,
                classSessionRepository,
                subscriptionRepository,
                userRepository,
                Clock.fixed(now, ZoneOffset.UTC),
                "UTC"
        );
    }

    private ClassBooking confirmedBooking() {
        ClassBooking booking = new ClassBooking();
        booking.setId(33L);
        booking.setClassSession(session);
        booking.setMember(member);
        booking.setSubscription(subscription);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setCreditStatus(BookingCreditStatus.DEDUCTED);
        return booking;
    }

    private void mockCancellation(ClassBooking booking) {
        when(userRepository.findById(7L)).thenReturn(Optional.of(member));
        when(classBookingRepository.findById(33L)).thenReturn(Optional.of(booking));
        when(classSessionRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(session));
        when(classBookingRepository.findByIdForUpdate(33L)).thenReturn(Optional.of(booking));
        when(subscriptionRepository.findByIdForUpdate(15L)).thenReturn(Optional.of(subscription));
    }
}
