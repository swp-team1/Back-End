package fpt.sportcentermanagement.modules.booking.service;

import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.booking.dto.BookingResponse;
import fpt.sportcentermanagement.modules.booking.dto.CreateBookingRequest;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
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
    private final ZoneId centerZone;

    public BookingService(
            ClassBookingRepository bookingRepository,
            ClassSessionRepository classSessionRepository,
            MemberSubscriptionRepository subscriptionRepository,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.bookingRepository = bookingRepository;
        this.classSessionRepository = classSessionRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional
    public BookingResponse createBooking(Long memberId, CreateBookingRequest request) {
        ClassSession session = classSessionRepository.findByIdForUpdate(request.classSessionId())
                .orElseThrow(() -> new ResourceNotFoundException("Class session", request.classSessionId()));
        MemberSubscription subscription = subscriptionRepository.findByIdForUpdate(request.subscriptionId())
                .orElseThrow(() -> new ResourceNotFoundException("Subscription", request.subscriptionId()));

        if (!Objects.equals(subscription.getMember().getId(), memberId)) {
            throw new ResourceNotFoundException("Subscription", request.subscriptionId());
        }
        if (subscription.getStatus() != SubscriptionStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.CONFLICT, "Subscription is not active");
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

        ClassBooking booking = new ClassBooking();
        booking.setClassSession(session);
        booking.setMember(subscription.getMember());
        booking.setSubscription(subscription);
        booking.setCreatedBy(subscription.getMember());
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setCreditStatus(remainingSessions != null ? BookingCreditStatus.DEDUCTED : BookingCreditStatus.NOT_APPLICABLE);
        booking.setBookedAt(Instant.now());

        subscriptionRepository.save(subscription);
        classSessionRepository.save(session);
        return BookingResponse.from(bookingRepository.save(booking));
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getBookingsForMember(Long memberId) {
        return bookingRepository.findByMemberIdAndDeletedAtIsNullOrderByBookedAtDesc(memberId)
                .stream()
                .map(BookingResponse::from)
                .toList();
    }
}
