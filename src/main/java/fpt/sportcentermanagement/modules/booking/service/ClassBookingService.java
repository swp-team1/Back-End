package fpt.sportcentermanagement.modules.booking.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.booking.dto.BookingRosterResponse;
import fpt.sportcentermanagement.modules.booking.dto.CancelBookingRequest;
import fpt.sportcentermanagement.modules.booking.dto.ClassBookingResponse;
import fpt.sportcentermanagement.modules.booking.dto.CreateBookingRequest;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

@Service
public class ClassBookingService {

    private static final long EARLY_CANCELLATION_HOURS = 12;

    private final ClassBookingRepository classBookingRepository;
    private final ClassSessionRepository classSessionRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final ZoneId centerZone;

    public ClassBookingService(
            ClassBookingRepository classBookingRepository,
            ClassSessionRepository classSessionRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            Clock clock,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.classBookingRepository = classBookingRepository;
        this.classSessionRepository = classSessionRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.clock = clock;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional
    public ClassBookingResponse bookForMember(
            Long actorId,
            Long memberId,
            CreateBookingRequest request) {
        User actor = findActiveUser(actorId);
        User member = findMember(memberId);
        if (actor.getRole() == UserRole.MEMBER) {
            if (!actor.getId().equals(member.getId())) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "Members can only book classes for themselves");
            }
        } else if (actor.getRole() != UserRole.RECEPTIONIST && actor.getRole() != UserRole.CENTER_MANAGER) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Only members and front-desk staff can create bookings");
        }

        ClassSession session = classSessionRepository.findByIdForUpdate(request.classSessionId())
                .orElseThrow(() -> new ResourceNotFoundException("Class session", request.classSessionId()));
        ensureBookable(session);
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(request.subscriptionId())
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", request.subscriptionId()));
        validateSubscription(subscription, member, session);

        ClassBooking booking = classBookingRepository.findByClassSessionIdAndMemberId(session.getId(), memberId)
                .orElseGet(ClassBooking::new);
        if (booking.getId() != null && booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Member already has a confirmed booking");
        }

        long confirmedBookings = classBookingRepository.countByClassSessionIdAndStatus(
                session.getId(),
                BookingStatus.CONFIRMED
        );
        if (confirmedBookings >= session.getSportClass().getMaxCapacity()) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class session is full");
        }

        BookingCreditStatus creditStatus = deductSessionCredit(subscription);
        booking.setClassSession(session);
        booking.setMember(member);
        booking.setSubscription(subscription);
        booking.setCreatedBy(actor);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setBookedAt(clock.instant());
        booking.setCancelledAt(null);
        booking.setCancelledBy(null);
        booking.setCancellationReason(null);
        booking.setCreditStatus(creditStatus);
        session.setCurrentBookings(Math.toIntExact(confirmedBookings + 1));
        return toBookingResponse(classBookingRepository.save(booking));
    }

    @Transactional
    public ClassBookingResponse cancelMemberBooking(
            Long actorId,
            Long bookingId,
            CancelBookingRequest request) {
        User actor = findActiveUser(actorId);
        if (actor.getRole() != UserRole.MEMBER) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "This operation is for members");
        }
        return cancelBooking(actor, bookingId, request.reason(), false);
    }

    @Transactional
    public ClassBookingResponse cancelBookingForStaff(
            Long actorId,
            Long bookingId,
            CancelBookingRequest request) {
        User actor = findActiveUser(actorId);
        if (actor.getRole() != UserRole.RECEPTIONIST && actor.getRole() != UserRole.CENTER_MANAGER) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Only front-desk staff can cancel bookings for members");
        }
        return cancelBooking(actor, bookingId, request.reason(), true);
    }

    @Transactional(readOnly = true)
    public List<ClassBookingResponse> getMemberBookings(Long actorId) {
        User member = findMember(actorId);
        return classBookingRepository.findByMemberIdOrderByBookedAtDesc(member.getId())
                .stream()
                .map(this::toBookingResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingRosterResponse> getSessionRoster(Long actorId, Long sessionId) {
        User actor = findActiveUser(actorId);
        ClassSession session = classSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", sessionId));
        if (actor.getRole() == UserRole.COACH) {
            if (!actor.getId().equals(session.getCoach().getId())) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "Coach can only view their assigned class roster");
            }
        } else if (actor.getRole() != UserRole.CENTER_MANAGER && actor.getRole() != UserRole.RECEPTIONIST) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "You are not allowed to view this class roster");
        }
        return classBookingRepository.findByClassSessionIdOrderByBookedAtAsc(sessionId)
                .stream()
                .filter(booking -> booking.getStatus() == BookingStatus.CONFIRMED)
                .map(this::toRosterResponse)
                .toList();
    }

    @Transactional
    public void cancelForCenterCancellation(ClassSession session, User manager) {
        if (manager.getRole() != UserRole.CENTER_MANAGER
                || manager.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Only an active Center Manager can cancel a class");
        }
        List<ClassBooking> confirmedBookings = classBookingRepository.findByClassSessionIdAndStatus(
                        session.getId(),
                        BookingStatus.CONFIRMED
                ).stream()
                .sorted(Comparator.comparing(booking -> booking.getSubscription().getId()))
                .toList();
        for (ClassBooking booking : confirmedBookings) {
            MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(
                            booking.getSubscription().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Subscription",
                            booking.getSubscription().getId()
                    ));
            restoreCredit(subscription, booking);
            markCancelled(booking, manager, "Class session cancelled by the center");
        }
    }

    private ClassBookingResponse cancelBooking(
            User actor,
            Long bookingId,
            String reason,
            boolean staffCancellation) {
        ClassBooking initialBooking = classBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Class booking", bookingId));
        ClassSession session = classSessionRepository.findByIdForUpdate(initialBooking.getClassSession().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Class session",
                        initialBooking.getClassSession().getId()
                ));
        ClassBooking booking = classBookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Class booking", bookingId));
        if (!booking.getClassSession().getId().equals(session.getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Booking session changed; retry the request");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Booking is already cancelled");
        }
        if (!staffCancellation && !booking.getMember().getId().equals(actor.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Members can only cancel their own bookings");
        }

        if (session.getStatus() != ClassSessionStatus.SCHEDULED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Booking cannot be cancelled for this session");
        }
        Instant sessionStart = sessionStart(session);
        if (!sessionStart.isAfter(clock.instant())) {
            throw new BusinessException(HttpStatus.CONFLICT, "A booking cannot be cancelled after the session starts");
        }

        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(
                        booking.getSubscription().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Subscription",
                        booking.getSubscription().getId()
                ));
        Instant refundCutoff = sessionStart.minusSeconds(EARLY_CANCELLATION_HOURS * 60 * 60);
        if (!clock.instant().isAfter(refundCutoff)) {
            restoreCredit(subscription, booking);
        }
        markCancelled(booking, actor, reason);
        decrementCurrentBookings(session);
        return toBookingResponse(booking);
    }

    private void ensureBookable(ClassSession session) {
        if (session.getStatus() != ClassSessionStatus.SCHEDULED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class session is not open for booking");
        }
        if (!sessionStart(session).isAfter(clock.instant())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class session has already started");
        }
    }

    private void validateSubscription(
            MemberSubscription subscription,
            User member,
            ClassSession session) {
        if (!subscription.getMember().getId().equals(member.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Subscription does not belong to this member");
        }
        if (subscription.getStatus() != SubscriptionStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not active");
        }
        LocalDate sessionDate = session.getSessionDate();
        if (sessionDate.isBefore(subscription.getStartDate()) || sessionDate.isAfter(subscription.getEndDate())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not valid on the class date");
        }
        if (subscription.getRemainingSessions() != null && subscription.getRemainingSessions() <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription has no remaining class credits");
        }
    }

    private BookingCreditStatus deductSessionCredit(MemberSubscription subscription) {
        if (subscription.getRemainingSessions() == null) {
            return BookingCreditStatus.NOT_APPLICABLE;
        }
        subscription.setRemainingSessions(subscription.getRemainingSessions() - 1);
        return BookingCreditStatus.DEDUCTED;
    }

    private void restoreCredit(MemberSubscription subscription, ClassBooking booking) {
        if (booking.getCreditStatus() != BookingCreditStatus.DEDUCTED) {
            return;
        }
        Integer remaining = subscription.getRemainingSessions();
        if (remaining == null) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Cannot refund a finite booking credit to an unlimited subscription"
            );
        }
        Integer limit = subscription.getSessionLimitAtPurchase();
        if (limit != null && remaining >= limit) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription credit balance is already at its limit");
        }
        subscription.setRemainingSessions(remaining + 1);
        booking.setCreditStatus(BookingCreditStatus.REFUNDED);
    }

    private void markCancelled(ClassBooking booking, User actor, String reason) {
        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(clock.instant());
        booking.setCancelledBy(actor);
        booking.setCancellationReason(reason == null || reason.isBlank() ? null : reason.trim());
    }

    private void decrementCurrentBookings(ClassSession session) {
        long confirmed = classBookingRepository.countByClassSessionIdAndStatus(
                session.getId(),
                BookingStatus.CONFIRMED
        );
        session.setCurrentBookings(Math.toIntExact(confirmed));
    }

    private User findActiveUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Account is not active");
        }
        return user;
    }

    private User findMember(Long memberId) {
        User member = findActiveUser(memberId);
        if (member.getRole() != UserRole.MEMBER) {
            throw new ResourceNotFoundException("Member", memberId);
        }
        return member;
    }

    private Instant sessionStart(ClassSession session) {
        return session.getSessionDate().atTime(session.getStartTime()).atZone(centerZone).toInstant();
    }

    private ClassBookingResponse toBookingResponse(ClassBooking booking) {
        return new ClassBookingResponse(
                booking.getId(),
                booking.getClassSession().getId(),
                booking.getMember().getId(),
                booking.getSubscription().getId(),
                booking.getStatus(),
                booking.getCreditStatus(),
                booking.getBookedAt(),
                booking.getCancelledAt(),
                booking.getCancellationReason()
        );
    }

    private BookingRosterResponse toRosterResponse(ClassBooking booking) {
        User member = booking.getMember();
        return new BookingRosterResponse(
                booking.getId(),
                member.getId(),
                member.getFullName(),
                member.getEmail(),
                member.getPhone(),
                booking.getStatus(),
                booking.getCreditStatus(),
                booking.getBookedAt()
        );
    }
}
