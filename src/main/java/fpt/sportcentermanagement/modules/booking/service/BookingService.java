package fpt.sportcentermanagement.modules.booking.service;

import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.PtBookingStatus;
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
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.pt.repository.PtBookingRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

@Service
public class BookingService {

    private final ClassBookingRepository bookingRepository;
    private final ClassSessionRepository classSessionRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final PtBookingRepository ptBookingRepository;
    private final ZoneId centerZone;
    private final long cancelCutoffHours;

    public BookingService(
            ClassBookingRepository bookingRepository,
            ClassSessionRepository classSessionRepository,
            MemberSubscriptionRepository subscriptionRepository,
            String centerTimeZone) {
        this(bookingRepository, classSessionRepository, subscriptionRepository, null, null, centerTimeZone, 12L);
    }

    public BookingService(
            ClassBookingRepository bookingRepository,
            ClassSessionRepository classSessionRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            String centerTimeZone,
            long cancelCutoffHours) {
        this(bookingRepository, classSessionRepository, subscriptionRepository,
                userRepository, null, centerTimeZone, cancelCutoffHours);
    }

    @Autowired
    public BookingService(
            ClassBookingRepository bookingRepository,
            ClassSessionRepository classSessionRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            PtBookingRepository ptBookingRepository,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone,
            @Value("${app.booking.cancel-cutoff-hours:12}") long cancelCutoffHours) {
        this.bookingRepository = bookingRepository;
        this.classSessionRepository = classSessionRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.ptBookingRepository = ptBookingRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
        this.cancelCutoffHours = Math.max(0L, cancelCutoffHours);
    }

    @Transactional
    public BookingResponse createBooking(Long memberId, CreateBookingRequest request) {
        return doCreateBooking(memberId, memberId, request.classSessionId(), request.subscriptionId());
    }

    @Transactional
    public BookingResponse createBookingForMemberByStaff(Long staffId, StaffCreateBookingRequest request) {
        if (userRepository == null) {
            throw new IllegalStateException("UserRepository is required for staff booking");
        }
        User member = userRepository.findByIdAndDeletedAtIsNull(request.memberId())
                .filter(u -> u.getRole() == UserRole.MEMBER)
                .orElseThrow(() -> new ResourceNotFoundException("Member", request.memberId()));
        userRepository.findByIdAndDeletedAtIsNull(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("User", staffId));
        return doCreateBooking(member.getId(), staffId, request.classSessionId(), request.subscriptionId());
    }

    @Transactional
    public BookingResponse cancelBooking(Long memberId, Long bookingId, String reason) {
        return doCancelBooking(memberId, memberId, false, bookingId, reason);
    }

    @Transactional
    public BookingResponse cancelBookingByStaff(Long staffId, Long bookingId, String reason) {
        return doCancelBooking(null, staffId, true, bookingId, reason);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingsForMember(Long memberId) {
        return bookingRepository.findByMemberIdAndDeletedAtIsNullOrderByBookedAtDesc(memberId)
                .stream()
                .map(BookingResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> listBookingsForStaff(Long memberId, Long classSessionId, BookingStatus status) {
        return bookingRepository.findByDeletedAtIsNullOrderByBookedAtDesc().stream()
                .filter(b -> memberId == null || b.getMember().getId().equals(memberId))
                .filter(b -> classSessionId == null || b.getClassSession().getId().equals(classSessionId))
                .filter(b -> status == null || b.getStatus() == status)
                .map(BookingResponse::from)
                .toList();
    }

    private BookingResponse doCreateBooking(Long memberId, Long actorId, Long classSessionId, Long subscriptionId) {
        // Share the member-row lock with PT booking so cross-type overlap checks cannot race.
        if (userRepository != null) {
            userRepository.findByIdForUpdateAndDeletedAtIsNull(memberId)
                    .filter(user -> user.getRole() == UserRole.MEMBER
                            && user.getAccountStatus()
                            == fpt.sportcentermanagement.common.enums.AccountStatus.ACTIVE)
                    .orElseThrow(() -> new ResourceNotFoundException("Member", memberId));
        }
        ClassSession session = classSessionRepository.findByIdForUpdate(classSessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", classSessionId));
        MemberSubscription subscription = resolveGroupSubscriptionForBooking(
                memberId, subscriptionId, session.getSessionDate()
        );
        if (subscription.getStatus() != SubscriptionStatus.ACTIVE
                && subscription.getStatus() != SubscriptionStatus.SCHEDULED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not active");
        }
        if (subscription.getPackageTypeAtPurchase() != null
                && subscription.getPackageTypeAtPurchase() != PackageType.GROUP_CLASS) {
            throw new BusinessException(HttpStatus.CONFLICT, "Personal training subscriptions cannot be used for group classes");
        }
        if (session.getStatus() != ClassSessionStatus.SCHEDULED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class session is not available for booking");
        }
        if (session.getSportClass().isDeleted()
                || !Boolean.TRUE.equals(session.getSportClass().getIsActive())
                || session.getRoom().isDeleted()
                || !Boolean.TRUE.equals(session.getRoom().getIsActive())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class or room is not active");
        }

        LocalDateTime sessionStart = LocalDateTime.of(session.getSessionDate(), session.getStartTime());
        if (!sessionStart.isAfter(LocalDateTime.now(centerZone))) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class session has already started");
        }
        if (session.getSessionDate().isBefore(subscription.getStartDate())
                || session.getSessionDate().isAfter(subscription.getEndDate())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not valid on the class session date");
        }
        if (bookingRepository.existsByClassSessionIdAndMemberIdAndStatusAndDeletedAtIsNull(
                session.getId(),
                memberId,
                BookingStatus.CONFIRMED
        )) {
            throw new BusinessException(HttpStatus.CONFLICT, "Member already has an active booking for this session");
        }
        if (ptBookingRepository != null && ptBookingRepository.existsMemberOverlap(
                memberId,
                session.getSessionDate(),
                session.getStartTime(),
                session.getEndTime(),
                PtBookingStatus.CANCELLED
        )) {
            throw new BusinessException(HttpStatus.CONFLICT, "Member has an overlapping PT session at this time");
        }
        if (bookingRepository.existsMemberSessionOverlap(
                memberId,
                session.getSessionDate(),
                session.getStartTime(),
                session.getEndTime(),
                BookingStatus.CONFIRMED,
                ClassSessionStatus.CANCELLED,
                session.getId()
        )) {
            throw new BusinessException(HttpStatus.CONFLICT, "Member has a booking that overlaps another class session");
        }
        if (session.getCurrentBookings() >= session.getCapacity()) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class session is full");
        }

        Integer remainingSessions = subscription.getRemainingSessions();
        if (remainingSessions != null && remainingSessions <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription has no remaining sessions");
        }

        if (remainingSessions != null) {
            subscription.setRemainingSessions(remainingSessions - 1);
        }
        session.setCurrentBookings(session.getCurrentBookings() + 1);

        User createdBy = Objects.equals(actorId, memberId) || userRepository == null
                ? subscription.getMember()
                : userRepository.findByIdAndDeletedAtIsNull(actorId)
                        .orElseThrow(() -> new ResourceNotFoundException("User", actorId));

        ClassBooking booking = new ClassBooking();
        booking.setClassSession(session);
        booking.setMember(subscription.getMember());
        booking.setSubscription(subscription);
        booking.setCreatedBy(createdBy);
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setCreditStatus(remainingSessions != null ? BookingCreditStatus.DEDUCTED : BookingCreditStatus.NOT_APPLICABLE);
        booking.setBookedAt(Instant.now());

        subscriptionRepository.save(subscription);
        classSessionRepository.save(session);
        return BookingResponse.from(bookingRepository.save(booking));
    }

    private BookingResponse doCancelBooking(
            Long expectedMemberId,
            Long actorId,
            boolean isStaff,
            Long bookingId,
            String reason) {
        ClassBooking bookingSnapshot = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
        Long sessionId = bookingSnapshot.getClassSession().getId();
        ClassSession session = classSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", sessionId));
        ClassBooking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking", bookingId));
        if (!sessionId.equals(booking.getClassSession().getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Booking changed concurrently; retry cancellation");
        }

        if (!isStaff && !Objects.equals(booking.getMember().getId(), expectedMemberId)) {
            throw new ResourceNotFoundException("Booking", bookingId);
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Booking is already cancelled");
        }

        LocalDateTime sessionStart = LocalDateTime.of(session.getSessionDate(), session.getStartTime());
        LocalDateTime nowCenter = LocalDateTime.now(centerZone);
        if (!sessionStart.isAfter(nowCenter)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Cannot cancel booking after the class session has started");
        }
        if (cancelCutoffHours > 0 && nowCenter.isAfter(sessionStart.minusHours(cancelCutoffHours))) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Booking cancellation window (" + cancelCutoffHours + "h before session) has passed"
            );
        }

        if (bookingRepository.cancelIfConfirmed(bookingId) != 1) {
            throw new BusinessException(HttpStatus.CONFLICT, "Booking is already cancelled");
        }

        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(booking.getSubscription().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", booking.getSubscription().getId()));

        if (booking.getCreditStatus() == BookingCreditStatus.DEDUCTED) {
            if (subscription.getRemainingSessions() != null) {
                subscription.setRemainingSessions(subscription.getRemainingSessions() + 1);
                subscriptionRepository.save(subscription);
            }
            booking.setCreditStatus(BookingCreditStatus.REFUNDED);
        }

        session.setCurrentBookings(Math.max(0, session.getCurrentBookings() - 1));
        classSessionRepository.save(session);

        User cancelledBy = Objects.equals(actorId, booking.getMember().getId()) || userRepository == null
                ? booking.getMember()
                : userRepository.findByIdAndDeletedAtIsNull(actorId)
                        .orElseThrow(() -> new ResourceNotFoundException("User", actorId));

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        booking.setCancelledBy(cancelledBy);
        booking.setCancellationReason(reason != null && !reason.isBlank() ? reason.trim() : null);

        return BookingResponse.from(bookingRepository.save(booking));
    }

    private MemberSubscription resolveGroupSubscriptionForBooking(
            Long memberId,
            Long subscriptionId,
            java.time.LocalDate sessionDate) {
        if (subscriptionId != null) {
            MemberSubscription explicit = subscriptionRepository.findByIdForUpdate(subscriptionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
            if (!Objects.equals(explicit.getMember().getId(), memberId)) {
                throw new ResourceNotFoundException("Subscription", subscriptionId);
            }
            return explicit;
        }
        List<MemberSubscription> active = subscriptionRepository.findValidGroupSubscriptionsForBooking(
                memberId, SubscriptionStatus.ACTIVE, sessionDate
        );
        if (!active.isEmpty()) {
            return active.get(0);
        }
        return subscriptionRepository.findValidGroupSubscriptionsForBooking(
                        memberId, SubscriptionStatus.SCHEDULED, sessionDate
                ).stream()
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.CONFLICT,
                        "No active group-class subscription is valid on the class session date"
                ));
    }
}
