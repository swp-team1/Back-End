package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionRequest;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClassSessionServiceTest {

    private static final Long SESSION_ID = 20L;
    private static final Long ACTOR_ID = 40L;
    private static final Long BOOKING_ID = 30L;
    private static final Long SUBSCRIPTION_ID = 50L;

    @Mock
    private ClassSessionRepository sessionRepository;
    @Mock
    private SportClassRepository sportClassRepository;
    @Mock
    private RoomRepository roomRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ClassBookingRepository bookingRepository;
    @Mock
    private MemberSubscriptionRepository subscriptionRepository;
    @Mock
    private NotificationService notificationService;

    private ClassSessionService service;
    private SportClass sportClass;
    private ClassSession session;

    @BeforeEach
    void setUp() {
        service = new ClassSessionService(
                sessionRepository,
                sportClassRepository,
                roomRepository,
                userRepository,
                bookingRepository,
                subscriptionRepository,
                notificationService,
                "Asia/Ho_Chi_Minh"
        );

        sportClass = new SportClass();
        sportClass.setId(10L);
        sportClass.setName("Yoga");
        sportClass.setMaxCapacity(10);
        sportClass.setIsActive(true);

        Room room = new Room();
        room.setId(11L);
        room.setName("Studio");
        room.setCapacity(10);
        room.setIsActive(true);
        org.mockito.Mockito.lenient()
                .when(roomRepository.findByIdForUpdateAndDeletedAtIsNull(11L))
                .thenReturn(Optional.of(room));

        User coach = new User();
        coach.setId(12L);
        coach.setRole(UserRole.COACH);
        org.mockito.Mockito.lenient()
                .when(userRepository.findByIdForUpdateAndDeletedAtIsNull(12L))
                .thenReturn(Optional.of(coach));

        session = new ClassSession();
        session.setId(SESSION_ID);
        session.setSportClass(sportClass);
        session.setRoom(room);
        session.setCoach(coach);
        session.setSessionDate(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(2));
        session.setStartTime(LocalTime.of(12, 0));
        session.setEndTime(LocalTime.of(13, 0));
        session.setCapacity(10);
        session.setCurrentBookings(1);
        session.setStatus(ClassSessionStatus.SCHEDULED);
    }

    @Test
    void rejectsMovingFutureSessionIntoThePast() {
        when(sessionRepository.findByIdAndDeletedAtIsNull(SESSION_ID)).thenReturn(Optional.of(session));
        when(sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(10L)).thenReturn(Optional.of(sportClass));
        when(sessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.update(SESSION_ID, ACTOR_ID, request(
                LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1),
                ClassSessionStatus.SCHEDULED
        ))).isInstanceOfSatisfying(BusinessException.class, exception ->
                assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void rejectsReopeningCancelledSession() {
        session.setStatus(ClassSessionStatus.CANCELLED);
        when(sessionRepository.findByIdAndDeletedAtIsNull(SESSION_ID)).thenReturn(Optional.of(session));
        when(sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(10L)).thenReturn(Optional.of(sportClass));
        when(sessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.update(SESSION_ID, ACTOR_ID, request(
                session.getSessionDate(),
                ClassSessionStatus.SCHEDULED
        ))).isInstanceOfSatisfying(BusinessException.class, exception ->
                assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void stoppingRecurringRuleCancelsFutureBookingsAndRefundsCreditOnlyOnce() {
        User member = new User();
        member.setId(60L);
        member.setRole(UserRole.MEMBER);
        User actor = new User();
        actor.setId(ACTOR_ID);

        MemberSubscription subscription = new MemberSubscription();
        subscription.setId(SUBSCRIPTION_ID);
        subscription.setMember(member);
        subscription.setRemainingSessions(1);
        subscription.setStatus(SubscriptionStatus.ACTIVE);

        ClassBooking booking = new ClassBooking();
        booking.setId(BOOKING_ID);
        booking.setClassSession(session);
        booking.setMember(member);
        booking.setSubscription(subscription);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setCreditStatus(BookingCreditStatus.DEDUCTED);

        when(sessionRepository.findUpcomingSessionIdsByScheduleRule(
                70L,
                ClassSessionStatus.SCHEDULED,
                LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))
        )).thenReturn(List.of(SESSION_ID), List.of());
        when(sessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));
        when(userRepository.findByIdAndDeletedAtIsNull(ACTOR_ID)).thenReturn(Optional.of(actor));
        when(bookingRepository.findByClassSessionIdAndStatusAndDeletedAtIsNull(
                SESSION_ID, BookingStatus.CONFIRMED
        )).thenReturn(List.of(booking));
        when(bookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(subscriptionRepository.findByIdForUpdate(SUBSCRIPTION_ID)).thenReturn(Optional.of(subscription));
        when(sessionRepository.save(any(ClassSession.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(bookingRepository.save(any(ClassBooking.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(subscriptionRepository.save(any(MemberSubscription.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.cancelFutureSessionsForRule(70L, ACTOR_ID)).isEqualTo(1);
        assertThat(service.cancelFutureSessionsForRule(70L, ACTOR_ID)).isZero();

        assertThat(session.getStatus()).isEqualTo(ClassSessionStatus.CANCELLED);
        assertThat(session.getCurrentBookings()).isZero();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCreditStatus()).isEqualTo(BookingCreditStatus.REFUNDED);
        assertThat(subscription.getRemainingSessions()).isEqualTo(2);
        verify(subscriptionRepository).save(subscription);

        InOrder lockOrder = inOrder(sessionRepository, bookingRepository, subscriptionRepository);
        lockOrder.verify(sessionRepository).findByIdForUpdate(SESSION_ID);
        lockOrder.verify(bookingRepository).findByIdForUpdate(BOOKING_ID);
        lockOrder.verify(subscriptionRepository).findByIdForUpdate(SUBSCRIPTION_ID);
    }

    @Test
    void rejectsCreatingSessionInThePast() {
        LocalDate yesterday = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1);

        assertThatThrownBy(() -> service.create(request(yesterday, ClassSessionStatus.SCHEDULED)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(exception.getMessage()).contains("past");
                });
    }

    @Test
    void rejectsDeletingPastOrCompletedSessionWithoutRefundingBookings() {
        session.setSessionDate(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).minusDays(1));
        session.setStatus(ClassSessionStatus.COMPLETED);
        when(bookingRepository.findByClassSessionIdAndStatusAndDeletedAtIsNull(
                SESSION_ID, BookingStatus.CONFIRMED
        )).thenReturn(List.of());
        when(sessionRepository.findByIdForUpdate(SESSION_ID)).thenReturn(Optional.of(session));

        assertThatThrownBy(() -> service.delete(SESSION_ID, ACTOR_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    private ClassSessionRequest request(LocalDate date, ClassSessionStatus status) {
        return new ClassSessionRequest(
                10L,
                12L,
                null,
                11L,
                date,
                LocalTime.of(12, 0),
                LocalTime.of(13, 0),
                10,
                status
        );
    }
}
