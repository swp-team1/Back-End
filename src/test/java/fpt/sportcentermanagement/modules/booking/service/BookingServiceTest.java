package fpt.sportcentermanagement.modules.booking.service;

import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.booking.dto.BookingResponse;
import fpt.sportcentermanagement.modules.booking.dto.CreateBookingRequest;
import fpt.sportcentermanagement.modules.booking.dto.StaffCreateBookingRequest;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final Long MEMBER_ID = 10L;
    private static final Long SESSION_ID = 20L;
    private static final Long SUBSCRIPTION_ID = 30L;

    @Mock
    private ClassBookingRepository bookingRepository;

    @Mock
    private ClassSessionRepository classSessionRepository;

    @Mock
    private MemberSubscriptionRepository subscriptionRepository;

    @Mock
    private UserRepository userRepository;

    private BookingService bookingService;
    private ClassSession session;
    private MemberSubscription subscription;

    @BeforeEach
    void setUp() {
        bookingService = new BookingService(
                bookingRepository,
                classSessionRepository,
                subscriptionRepository,
                userRepository,
                "Asia/Ho_Chi_Minh",
                12
        );

        User member = new User();
        member.setId(MEMBER_ID);
        member.setRole(UserRole.MEMBER);
        lenient().when(userRepository.findByIdForUpdateAndDeletedAtIsNull(MEMBER_ID)).thenReturn(Optional.of(member));

        SportClass sportClass = new SportClass();
        sportClass.setName("Harness class");
        sportClass.setIsActive(true);

        Room room = new Room();
        room.setName("Studio A");
        room.setCapacity(10);
        room.setIsActive(true);

        session = new ClassSession();
        session.setId(SESSION_ID);
        session.setSportClass(sportClass);
        session.setRoom(room);
        session.setSessionDate(LocalDate.now().plusDays(2));
        session.setStartTime(LocalTime.of(12, 0));
        session.setEndTime(LocalTime.of(13, 0));
        session.setStatus(ClassSessionStatus.SCHEDULED);
        session.setCapacity(10);
        session.setCurrentBookings(0);

        subscription = new MemberSubscription();
        subscription.setId(SUBSCRIPTION_ID);
        subscription.setMember(member);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setPackageTypeAtPurchase(PackageType.GROUP_CLASS);
        subscription.setStartDate(LocalDate.now());
        subscription.setEndDate(LocalDate.now().plusDays(30));
        subscription.setRemainingSessions(2);

        when(classSessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));
        lenient().when(subscriptionRepository.findByIdForUpdate(SUBSCRIPTION_ID)).thenReturn(Optional.of(subscription));
        lenient().when(subscriptionRepository.findValidGroupSubscriptionsForBooking(
                MEMBER_ID, SubscriptionStatus.ACTIVE, session.getSessionDate()
        )).thenReturn(List.of(subscription));
    }

    @Test
    void createsBookingAndConsumesOneCredit() {
        when(bookingRepository.existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
                SESSION_ID,
                MEMBER_ID,
                BookingStatus.CONFIRMED
        )).thenReturn(false);
        when(bookingRepository.save(any(ClassBooking.class))).thenAnswer(invocation -> {
            ClassBooking booking = invocation.getArgument(0);
            booking.setId(40L);
            return booking;
        });

        BookingResponse response = bookingService.createBooking(
                MEMBER_ID,
                new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID)
        );

        assertThat(response.id()).isEqualTo(40L);
        assertThat(response.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(subscription.getRemainingSessions()).isEqualTo(1);
        assertThat(session.getCurrentBookings()).isEqualTo(1);
        verify(subscriptionRepository).save(subscription);
        verify(classSessionRepository).save(session);
    }

    @Test
    void rejectsOverlappingBookingForMemberBeforeConsumingCredit() {
        when(bookingRepository.existsMemberSessionOverlap(
                MEMBER_ID,
                session.getSessionDate(),
                session.getStartTime(),
                session.getEndTime(),
                BookingStatus.CONFIRMED,
                ClassSessionStatus.CANCELLED,
                session.getId()
        )).thenReturn(true);

        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID,
                new CreateBookingRequest(SESSION_ID, null)
        )).isInstanceOfSatisfying(BusinessException.class, ex -> {
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getMessage()).contains("overlaps");
        });

        assertThat(subscription.getRemainingSessions()).isEqualTo(2);
        assertThat(session.getCurrentBookings()).isZero();
        verify(bookingRepository, never()).save(any(ClassBooking.class));
    }

    @Test
    void rejectsOverlappingBookingForStaffAndLocksMemberBeforeSession() {
        User member = subscription.getMember();
        User staff = new User();
        staff.setId(99L);
        staff.setRole(UserRole.RECEPTIONIST);
        when(userRepository.findByIdAndDeletedAtIsNull(MEMBER_ID)).thenReturn(Optional.of(member));
        when(userRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(staff));
        when(bookingRepository.existsMemberSessionOverlap(
                MEMBER_ID,
                session.getSessionDate(),
                session.getStartTime(),
                session.getEndTime(),
                BookingStatus.CONFIRMED,
                ClassSessionStatus.CANCELLED,
                session.getId()
        )).thenReturn(true);

        assertThatThrownBy(() -> bookingService.createBookingForMemberByStaff(
                99L,
                new StaffCreateBookingRequest(MEMBER_ID, SESSION_ID, null)
        )).isInstanceOf(BusinessException.class);

        InOrder locks = inOrder(userRepository, classSessionRepository, subscriptionRepository);
        locks.verify(userRepository).findByIdForUpdateAndDeletedAtIsNull(MEMBER_ID);
        locks.verify(classSessionRepository).findByIdForUpdate(SESSION_ID);
        locks.verify(subscriptionRepository).findValidGroupSubscriptionsForBooking(
                MEMBER_ID, SubscriptionStatus.ACTIVE, session.getSessionDate()
        );
        assertThat(subscription.getRemainingSessions()).isEqualTo(2);
        verify(bookingRepository, never()).save(any(ClassBooking.class));
    }

    @Test
    void rejectsDuplicateWithoutConsumingCreditOrCapacity() {
        when(bookingRepository.existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
                SESSION_ID,
                MEMBER_ID,
                BookingStatus.CONFIRMED
        )).thenReturn(true);

        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID,
                new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID)
        )).isInstanceOfSatisfying(BusinessException.class, exception ->
                assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        assertThat(subscription.getRemainingSessions()).isEqualTo(2);
        assertThat(session.getCurrentBookings()).isZero();
        verify(bookingRepository, never()).save(any(ClassBooking.class));
    }

    @Test
    void rejectsFullSessionWithoutConsumingCredit() {
        session.setCurrentBookings(10);
        when(bookingRepository.existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
                SESSION_ID,
                MEMBER_ID,
                BookingStatus.CONFIRMED
        )).thenReturn(false);

        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID,
                new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID)
        )).isInstanceOfSatisfying(BusinessException.class, exception ->
                assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        assertThat(subscription.getRemainingSessions()).isEqualTo(2);
        verify(bookingRepository, never()).save(any(ClassBooking.class));
    }

    @Test
    void rejectsBookingWhenMemberHasNoValidGroupSubscription() {
        when(subscriptionRepository.findValidGroupSubscriptionsForBooking(
                MEMBER_ID, SubscriptionStatus.ACTIVE, session.getSessionDate()
        )).thenReturn(List.of());

        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID,
                new CreateBookingRequest(SESSION_ID, null)
        )).isInstanceOfSatisfying(BusinessException.class, ex -> {
            assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(ex.getMessage()).contains("No active group-class subscription");
        });

        assertThat(subscription.getRemainingSessions()).isEqualTo(2);
        verify(bookingRepository, never()).save(any(ClassBooking.class));
    }

    @Test
    void rejectsSubscriptionWithoutRemainingCredits() {
        subscription.setRemainingSessions(0);
        when(bookingRepository.existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
                SESSION_ID,
                MEMBER_ID,
                BookingStatus.CONFIRMED
        )).thenReturn(false);

        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID,
                new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID)
        )).isInstanceOfSatisfying(BusinessException.class, exception ->
                assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        assertThat(subscription.getRemainingSessions()).isZero();
        assertThat(session.getCurrentBookings()).isZero();
        verify(bookingRepository, never()).save(any(ClassBooking.class));
    }

    @Test
    void setsNotApplicableCreditStatusForUnlimitedSubscription() {
        subscription.setRemainingSessions(null);
        when(bookingRepository.existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
                SESSION_ID, MEMBER_ID, BookingStatus.CONFIRMED
        )).thenReturn(false);
        when(bookingRepository.save(any(ClassBooking.class))).thenAnswer(invocation -> {
            ClassBooking b = invocation.getArgument(0);
            b.setId(41L);
            return b;
        });

        bookingService.createBooking(MEMBER_ID, new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID));

        ArgumentCaptor<ClassBooking> captor = ArgumentCaptor.forClass(ClassBooking.class);
        verify(bookingRepository).save(captor.capture());
        assertThat(captor.getValue().getCreditStatus()).isEqualTo(BookingCreditStatus.NOT_APPLICABLE);
    }

    @Test
    void rejectsInactiveSportClassOrPastSessionOrOutsideSubscriptionWindow() {
        session.getSportClass().setIsActive(false);
        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID, new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID)))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        session.getSportClass().setIsActive(true);
        session.setSessionDate(LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID, new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID)))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));

        session.setSessionDate(LocalDate.now().plusDays(45));
        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID, new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID)))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void enforcesBr07TwelveHourCancelCutoffForMembersAndStaffAndRefundsOnlyOnce() {
        ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
        User staff = new User();
        staff.setId(99L);
        staff.setRole(UserRole.RECEPTIONIST);
        when(userRepository.findByIdAndDeletedAtIsNull(99L)).thenReturn(Optional.of(staff));
        LocalDateTime soonStart = LocalDateTime.now(zone).plusHours(6);
        session.setSessionDate(soonStart.toLocalDate());
        session.setStartTime(soonStart.toLocalTime().withSecond(0).withNano(0));
        session.setEndTime(session.getStartTime().plusHours(1));
        session.setCurrentBookings(1);

        ClassBooking booking = new ClassBooking();
        booking.setId(77L);
        booking.setClassSession(session);
        booking.setMember(subscription.getMember());
        booking.setSubscription(subscription);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setCreditStatus(BookingCreditStatus.DEDUCTED);

        when(bookingRepository.findById(77L)).thenReturn(Optional.of(booking));
        when(bookingRepository.findByIdForUpdate(77L)).thenReturn(Optional.of(booking));
        when(bookingRepository.cancelIfConfirmed(77L)).thenReturn(1);
        when(subscriptionRepository.findByIdForUpdate(SUBSCRIPTION_ID)).thenReturn(Optional.of(subscription));
        when(bookingRepository.save(any(ClassBooking.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> bookingService.cancelBooking(MEMBER_ID, 77L, "Too late"))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getMessage()).contains("12h");
                });
        assertThat(subscription.getRemainingSessions()).isEqualTo(2);

        assertThatThrownBy(() -> bookingService.cancelBookingByStaff(99L, 77L, "Too late"))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getMessage()).contains("12h");
                });
        assertThat(subscription.getRemainingSessions()).isEqualTo(2);

        LocalDateTime safeStart = LocalDateTime.now(zone).plusHours(13);
        session.setSessionDate(safeStart.toLocalDate());
        session.setStartTime(safeStart.toLocalTime().withSecond(0).withNano(0));
        session.setEndTime(session.getStartTime().plusHours(1));
        BookingResponse staffCancelled = bookingService.cancelBookingByStaff(99L, 77L, "Within cutoff");
        assertThat(staffCancelled.status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(staffCancelled.creditStatus()).isEqualTo(BookingCreditStatus.REFUNDED);
        assertThat(subscription.getRemainingSessions()).isEqualTo(3);

        assertThatThrownBy(() -> bookingService.cancelBookingByStaff(99L, 77L, "Repeat"))
                .isInstanceOf(BusinessException.class);
        assertThat(subscription.getRemainingSessions()).isEqualTo(3);

        InOrder lockOrder = inOrder(classSessionRepository, bookingRepository);
        lockOrder.verify(classSessionRepository).findByIdForUpdate(SESSION_ID);
        lockOrder.verify(bookingRepository).findByIdForUpdate(77L);
    }

    @Test
    void rejectsPtSubscriptionForGroupClassBooking() {
        subscription.setPackageTypeAtPurchase(PackageType.PERSONAL_TRAINING);

        assertThatThrownBy(() -> bookingService.createBooking(
                MEMBER_ID, new CreateBookingRequest(SESSION_ID, SUBSCRIPTION_ID)))
                .isInstanceOfSatisfying(BusinessException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getMessage()).contains("Personal training");
                });
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void usesExplicitSubscriptionIdWhenProvidedAndAllowsScheduledGroupSubscriptionValidOnSessionDate() {
        MemberSubscription scheduledSub = new MemberSubscription();
        scheduledSub.setId(99L);
        scheduledSub.setMember(subscription.getMember());
        scheduledSub.setStatus(SubscriptionStatus.SCHEDULED);
        scheduledSub.setPackageTypeAtPurchase(PackageType.GROUP_CLASS);
        scheduledSub.setStartDate(LocalDate.now().plusDays(1));
        scheduledSub.setEndDate(LocalDate.now().plusDays(30));
        scheduledSub.setRemainingSessions(5);

        when(subscriptionRepository.findByIdForUpdate(99L)).thenReturn(Optional.of(scheduledSub));
        when(bookingRepository.existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
                SESSION_ID, MEMBER_ID, BookingStatus.CONFIRMED
        )).thenReturn(false);
        when(bookingRepository.save(any(ClassBooking.class))).thenAnswer(inv -> {
            ClassBooking b = inv.getArgument(0);
            b.setId(88L);
            return b;
        });

        BookingResponse response = bookingService.createBooking(
                MEMBER_ID, new CreateBookingRequest(SESSION_ID, 99L)
        );

        assertThat(response.subscriptionId()).isEqualTo(99L);
        assertThat(scheduledSub.getRemainingSessions()).isEqualTo(4);
        assertThat(subscription.getRemainingSessions()).isEqualTo(2);
    }
}
