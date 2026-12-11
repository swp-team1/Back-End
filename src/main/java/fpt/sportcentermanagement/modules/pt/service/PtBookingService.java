package fpt.sportcentermanagement.modules.pt.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.common.enums.PtCreditStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.membership.service.MembershipPackageService;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.pt.dto.PtBookingRequest;
import fpt.sportcentermanagement.modules.pt.dto.PtBookingResponse;
import fpt.sportcentermanagement.modules.pt.dto.PtStaffBookingRequest;
import fpt.sportcentermanagement.modules.pt.entity.PtBooking;
import fpt.sportcentermanagement.modules.pt.repository.PtBookingRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/**
 * PT 1-1 booking lifecycle: create (member/staff), cancel with refund rules, complete / no-show, and listings.
 * Lock order is always user rows (ascending id) -> subscription so concurrent bookings cannot deadlock or double-spend.
 */
@Service
public class PtBookingService {

    private final PtBookingRepository bookingRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final ClassSessionRepository classSessionRepository;
    private final ClassBookingRepository classBookingRepository;
    private final PtAvailabilityService availabilityService;
    private final NotificationService notificationService;
    private final ZoneId centerZone;
    private final long cancelCutoffHours;

    public PtBookingService(
            PtBookingRepository bookingRepository,
            MemberSubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            ClassSessionRepository classSessionRepository,
            ClassBookingRepository classBookingRepository,
            PtAvailabilityService availabilityService,
            NotificationService notificationService,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone,
            @Value("${app.pt.cancel-cutoff-hours:12}") long cancelCutoffHours) {
        this.bookingRepository = bookingRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.classSessionRepository = classSessionRepository;
        this.classBookingRepository = classBookingRepository;
        this.availabilityService = availabilityService;
        this.notificationService = notificationService;
        this.centerZone = ZoneId.of(centerTimeZone);
        this.cancelCutoffHours = Math.max(0L, cancelCutoffHours);
    }

    @Transactional
    public PtBookingResponse createForMember(Long memberId, PtBookingRequest request) {
        return doCreate(memberId, memberId, request.coachId(), request.subscriptionId(),
                request.bookingDate(), request.startTime(), request.notes());
    }

    @Transactional
    public PtBookingResponse createForMemberByStaff(Long staffId, PtStaffBookingRequest request) {
        return doCreate(request.memberId(), staffId, request.coachId(), request.subscriptionId(),
                request.bookingDate(), request.startTime(), request.notes());
    }

    @Transactional
    public PtBookingResponse cancel(Long actorId, UserRole role, Long bookingId, String reason) {
        PtBooking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("PT booking", bookingId));
        assertCanAccess(actorId, role, booking, bookingId);
        if (booking.getStatus() != PtBookingStatus.CONFIRMED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Only confirmed PT bookings can be cancelled");
        }

        LocalDateTime now = LocalDateTime.now(centerZone);
        LocalDateTime sessionStart = LocalDateTime.of(booking.getBookingDate(), booking.getStartTime());
        LocalDateTime sessionEnd = LocalDateTime.of(booking.getBookingDate(), booking.getEndTime());
        if (!now.isBefore(sessionEnd) && role != UserRole.MEMBER && role != UserRole.RECEPTIONIST) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "A PT session cannot be cancelled after it has ended; mark it COMPLETED or NO_SHOW"
            );
        }

        boolean memberSide = role == UserRole.MEMBER || role == UserRole.RECEPTIONIST;
        if (memberSide) {
            if (now.isAfter(sessionStart.minusHours(cancelCutoffHours))) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "PT bookings can only be cancelled at least " + cancelCutoffHours + "h before the start"
                );
            }
        }

        if (booking.getCreditStatus() == PtCreditStatus.DEDUCTED) {
            MemberSubscription subscription = subscriptionRepository
                    .findByIdForUpdate(booking.getSubscription().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Subscription", booking.getSubscription().getId()));
            refundCredit(subscription);
            booking.setCreditStatus(PtCreditStatus.REFUNDED);
        }
        booking.setStatus(PtBookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        booking.setCancelledBy(userRepository.findByIdAndDeletedAtIsNull(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", actorId)));
        booking.setCancellationReason(reason != null && !reason.isBlank() ? reason.trim() : null);
        PtBooking saved = bookingRepository.save(booking);

        if (!Objects.equals(actorId, booking.getMember().getId())) {
            notificationService.create(
                    booking.getMember().getId(),
                    NotificationType.PT_BOOKING_CANCELLED,
                    "PT session cancelled",
                    "Your PT session on " + booking.getBookingDate() + " at " + booking.getStartTime()
                            + " was cancelled and your credit has been refunded."
            );
        }
        return PtBookingResponse.from(saved);
    }

    @Transactional
    public PtBookingResponse updateStatus(
            Long actorId, UserRole role, Long bookingId, PtBookingStatus status, String notes) {
        if (status != PtBookingStatus.COMPLETED && status != PtBookingStatus.NO_SHOW) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Status must be COMPLETED or NO_SHOW");
        }
        if (role != UserRole.COACH && role != UserRole.MANAGER) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Only the coach or a manager can update PT status");
        }
        PtBooking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("PT booking", bookingId));
        assertCanAccess(actorId, role, booking, bookingId);
        if (booking.getStatus() != PtBookingStatus.CONFIRMED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Only confirmed PT bookings can be updated");
        }
        if (LocalDateTime.of(booking.getBookingDate(), booking.getStartTime()).isAfter(LocalDateTime.now(centerZone))) {
            throw new BusinessException(HttpStatus.CONFLICT, "PT session has not started yet");
        }
        booking.setStatus(status);
        booking.setCompletedAt(Instant.now());
        if (status == PtBookingStatus.NO_SHOW) {
            booking.setCreditStatus(PtCreditStatus.FORFEITED);
        }
        if (notes != null && !notes.isBlank()) {
            booking.setNotes(notes.trim());
        }
        return PtBookingResponse.from(bookingRepository.save(booking));
    }

    @Transactional(readOnly = true)
    public List<PtBookingResponse> listForMember(
            Long memberId, PtBookingStatus status, LocalDate fromDate, LocalDate toDate) {
        return search(memberId, null, status, fromDate, toDate);
    }

    @Transactional(readOnly = true)
    public List<PtBookingResponse> listForCoach(
            Long coachId, PtBookingStatus status, LocalDate fromDate, LocalDate toDate) {
        return search(null, coachId, status, fromDate, toDate);
    }

    @Transactional(readOnly = true)
    public List<PtBookingResponse> listForStaff(
            Long memberId, Long coachId, PtBookingStatus status, LocalDate fromDate, LocalDate toDate) {
        return search(memberId, coachId, status, fromDate, toDate);
    }

    private List<PtBookingResponse> search(
            Long memberId, Long coachId, PtBookingStatus status, LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "toDate must be on or after fromDate");
        }
        return bookingRepository.search(memberId, coachId, status, fromDate, toDate).stream()
                .map(PtBookingResponse::from)
                .toList();
    }

    private PtBookingResponse doCreate(
            Long memberId, Long actorId, Long coachId, Long subscriptionId,
            LocalDate date, LocalTime start, String notes) {
        User[] locked = lockMemberAndCoach(memberId, coachId);
        User member = locked[0];
        User coach = locked[1];
        if (member.getRole() != UserRole.MEMBER || member.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new ResourceNotFoundException("Member", memberId);
        }
        if (coach.getRole() != UserRole.COACH || coach.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Active coach not found");
        }

        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
        if (!Objects.equals(subscription.getMember().getId(), memberId)) {
            throw new ResourceNotFoundException("Subscription", subscriptionId);
        }
        if (subscription.getPackageTypeAtPurchase() != PackageType.PERSONAL_TRAINING) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not a personal training package");
        }
        if (subscription.getStatus() != SubscriptionStatus.ACTIVE
                && subscription.getStatus() != SubscriptionStatus.SCHEDULED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not paid and active");
        }
        if (subscription.getRemainingSessions() == null || subscription.getRemainingSessions() <= 0) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription has no remaining sessions");
        }
        if (date.isBefore(subscription.getStartDate()) || date.isAfter(subscription.getEndDate())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not valid on the booking date");
        }

        if (!PtAvailabilityService.isOnGrid(start)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "startTime must be aligned to 15-minute steps");
        }
        int duration = subscription.getSessionDurationMinutesAtPurchase() != null
                ? subscription.getSessionDurationMinutesAtPurchase()
                : MembershipPackageService.DEFAULT_PT_DURATION_MINUTES;
        int endMinutes = PtAvailabilityService.minutes(start) + duration;
        if (endMinutes >= 24 * 60) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Session must end before midnight");
        }
        LocalTime end = LocalTime.of(endMinutes / 60, endMinutes % 60);
        if (!LocalDateTime.of(date, start).isAfter(LocalDateTime.now(centerZone))) {
            throw new BusinessException(HttpStatus.CONFLICT, "PT session start time must be in the future");
        }
        if (!availabilityService.isWithinAvailability(coachId, date, start, end)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Requested time is outside the coach's availability");
        }
        if (bookingRepository.existsCoachOverlap(coachId, date, start, end, PtBookingStatus.CANCELLED)
                || classSessionRepository.existsCoachOverlap(
                coachId, date, start, end, null, ClassSessionStatus.CANCELLED)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Coach is not free at the requested time");
        }
        if (bookingRepository.existsMemberOverlap(memberId, date, start, end, PtBookingStatus.CANCELLED)
                || classBookingRepository.existsMemberSessionOverlap(
                memberId, date, start, end,
                fpt.sportcentermanagement.common.enums.BookingStatus.CONFIRMED,
                ClassSessionStatus.CANCELLED,
                null)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Member already has another booking at this time");
        }

        subscription.setRemainingSessions(subscription.getRemainingSessions() - 1);
        subscriptionRepository.save(subscription);

        User createdBy = Objects.equals(actorId, memberId)
                ? member
                : userRepository.findByIdAndDeletedAtIsNull(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", actorId));
        PtBooking booking = new PtBooking();
        booking.setMember(member);
        booking.setCoach(coach);
        booking.setSubscription(subscription);
        booking.setCreatedBy(createdBy);
        booking.setBookingDate(date);
        booking.setStartTime(start);
        booking.setEndTime(end);
        booking.setStatus(PtBookingStatus.CONFIRMED);
        booking.setCreditStatus(PtCreditStatus.DEDUCTED);
        booking.setBookedAt(Instant.now());
        booking.setNotes(notes != null && !notes.isBlank() ? notes.trim() : null);
        PtBooking saved = bookingRepository.save(booking);

        if (!Objects.equals(actorId, memberId)) {
            notificationService.create(
                    memberId,
                    NotificationType.PT_BOOKING_CONFIRMED,
                    "PT session booked",
                    "A PT session with " + coach.getFullName() + " was booked for you on "
                            + date + " at " + start + "."
            );
        }
        return PtBookingResponse.from(saved);
    }

    private User[] lockMemberAndCoach(Long memberId, Long coachId) {
        if (Objects.equals(memberId, coachId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Member and coach must be different users");
        }
        boolean memberFirst = memberId < coachId;
        User first = lockUser(memberFirst ? memberId : coachId, memberFirst ? "Member" : "Coach");
        User second = lockUser(memberFirst ? coachId : memberId, memberFirst ? "Coach" : "Member");
        return memberFirst ? new User[]{first, second} : new User[]{second, first};
    }

    private User lockUser(Long id, String label) {
        return userRepository.findByIdForUpdateAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException(label, id));
    }

    private void assertCanAccess(Long actorId, UserRole role, PtBooking booking, Long bookingId) {
        boolean allowed = switch (role) {
            case MANAGER, RECEPTIONIST -> true;
            case MEMBER -> Objects.equals(booking.getMember().getId(), actorId);
            case COACH -> Objects.equals(booking.getCoach().getId(), actorId);
        };
        if (!allowed) {
            throw new ResourceNotFoundException("PT booking", bookingId);
        }
    }

    private void refundCredit(MemberSubscription subscription) {
        Integer remaining = subscription.getRemainingSessions();
        if (remaining == null) {
            return;
        }
        Integer limit = subscription.getSessionLimitAtPurchase();
        int refunded = remaining + 1;
        subscription.setRemainingSessions(limit != null ? Math.min(limit, refunded) : refunded);
        subscriptionRepository.save(subscription);
    }
}
