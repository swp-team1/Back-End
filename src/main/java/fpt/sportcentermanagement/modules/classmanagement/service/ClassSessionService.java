package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingCreditStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.booking.entity.ClassBooking;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.attendance.repository.AttendanceRecordRepository;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionResponse;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.pt.repository.PtBookingRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Set;

@Service
public class ClassSessionService {

    private final ClassSessionRepository sessionRepository;
    private final SportClassRepository sportClassRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final ClassBookingRepository bookingRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final NotificationService notificationService;
    private final PtBookingRepository ptBookingRepository;
    private final ZoneId centerZone;

    @Autowired(required = false)
    private AttendanceRecordRepository attendanceRepository;

    public ClassSessionService(
            ClassSessionRepository sessionRepository,
            SportClassRepository sportClassRepository,
            RoomRepository roomRepository,
            UserRepository userRepository,
            ClassBookingRepository bookingRepository,
            MemberSubscriptionRepository subscriptionRepository,
            NotificationService notificationService,
            String centerTimeZone) {
        this(sessionRepository, sportClassRepository, roomRepository, userRepository, bookingRepository,
                subscriptionRepository, notificationService, null, centerTimeZone);
    }

    @Autowired
    public ClassSessionService(
            ClassSessionRepository sessionRepository,
            SportClassRepository sportClassRepository,
            RoomRepository roomRepository,
            UserRepository userRepository,
            ClassBookingRepository bookingRepository,
            MemberSubscriptionRepository subscriptionRepository,
            NotificationService notificationService,
            PtBookingRepository ptBookingRepository,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.sessionRepository = sessionRepository;
        this.sportClassRepository = sportClassRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.bookingRepository = bookingRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.notificationService = notificationService;
        this.ptBookingRepository = ptBookingRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public List<ClassSessionResponse> list(
            LocalDate startDate,
            LocalDate endDate,
            Long sportClassId,
            Long disciplineId,
            Long roomId,
            Long coachId,
            ClassSessionStatus status) {
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endDate must be on or after startDate");
        }
        Specification<ClassSession> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("sessionDate"), startDate));
            }
            if (endDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("sessionDate"), endDate));
            }
            if (sportClassId != null) {
                predicates.add(cb.equal(root.get("sportClass").get("id"), sportClassId));
            }
            if (disciplineId != null) {
                predicates.add(cb.equal(root.get("sportClass").get("discipline").get("id"), disciplineId));
            }
            if (roomId != null) {
                predicates.add(cb.equal(root.get("room").get("id"), roomId));
            }
            if (coachId != null) {
                predicates.add(cb.or(
                        cb.equal(root.get("coach").get("id"), coachId),
                        cb.equal(root.get("substituteCoach").get("id"), coachId)
                ));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Sort sort = Sort.by(Sort.Order.asc("sessionDate"), Sort.Order.asc("startTime"));
        return sessionRepository.findAll(spec, sort).stream()
                .map(ClassSessionResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassSessionResponse> getWeeklySchedule(
            LocalDate weekStart,
            Long sportClassId,
            Long disciplineId,
            Long roomId,
            Long coachId) {
        LocalDate monday = weekStart != null
                ? weekStart
                : LocalDate.now(centerZone).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);
        return list(monday, sunday, sportClassId, disciplineId, roomId, coachId, null);
    }

    @Transactional(readOnly = true)
    public ClassSessionResponse get(Long id) {
        return ClassSessionResponse.from(requireSession(id));
    }

    @Transactional
    public ClassSessionResponse create(ClassSessionRequest request) {
        validateTimeRange(request.startTime(), request.endTime());
        LocalDateTime requestedStart = LocalDateTime.of(request.sessionDate(), request.startTime());
        if (!requestedStart.isAfter(LocalDateTime.now(centerZone))) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class sessions cannot be created in the past");
        }

        lockUserRows(java.util.stream.Stream.of(request.coachId(), request.substituteCoachId())
                .filter(Objects::nonNull)
                .toList());
        SportClass sportClass = sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(request.sportClassId())
                .filter(sc -> Boolean.TRUE.equals(sc.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active sport class not found"));
        Room room = roomRepository.findByIdForUpdateAndDeletedAtIsNull(request.roomId())
                .filter(r -> Boolean.TRUE.equals(r.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active room not found"));
        User coach = requireActiveCoach(request.coachId(), "Primary coach");
        User subCoach = request.substituteCoachId() != null
                ? requireActiveCoach(request.substituteCoachId(), "Substitute coach")
                : null;
        if (subCoach != null && Objects.equals(subCoach.getId(), coach.getId())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Substitute coach must differ from primary coach");
        }

        int capacity = resolveCapacity(request.capacity(), sportClass, room);
        if (sessionRepository.existsBySportClassIdAndSessionDateAndStartTimeAndDeletedAtIsNull(
                sportClass.getId(), request.sessionDate(), request.startTime())) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "A session for this class at the same date and start time already exists"
            );
        }

        ClassSessionStatus status = request.status() != null ? request.status() : ClassSessionStatus.SCHEDULED;
        if (status != ClassSessionStatus.CANCELLED) {
            assertNoScheduleConflicts(
                    room.getId(), coach.getId(), subCoach != null ? subCoach.getId() : null,
                    request.sessionDate(), request.startTime(), request.endTime(), null
            );
        }

        ClassSession session = new ClassSession();
        session.setSportClass(sportClass);
        session.setCoach(coach);
        session.setSubstituteCoach(subCoach);
        session.setRoom(room);
        session.setSessionDate(request.sessionDate());
        session.setStartTime(request.startTime());
        session.setEndTime(request.endTime());
        session.setCapacity(capacity);
        session.setCurrentBookings(0);
        session.setStatus(status);
        return ClassSessionResponse.from(sessionRepository.save(session));
    }

    @Transactional
    public ClassSessionResponse update(Long id, Long actorId, ClassSessionRequest request) {
        validateTimeRange(request.startTime(), request.endTime());
        ClassSession snapshot = sessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", id));
        Long snapshotSportClassId = snapshot.getSportClass().getId();
        SportClass sportClass = null;
        for (Long sportClassId : new TreeSet<>(List.of(snapshotSportClassId, request.sportClassId()))) {
            SportClass lockedSportClass = sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(sportClassId)
                    .orElseThrow(() -> new ResourceNotFoundException("Sport class", sportClassId));
            if (sportClassId.equals(request.sportClassId())) {
                sportClass = lockedSportClass;
            }
        }
        List<ClassBooking> previouslyConfirmed = lockConfirmedBookings(id);
        Set<Long> lockedMemberIds = previouslyConfirmed.stream()
                .map(booking -> booking.getMember().getId())
                .collect(java.util.stream.Collectors.toCollection(HashSet::new));
        List<Long> userIdsToLock = new ArrayList<>(lockedMemberIds);
        userIdsToLock.add(request.coachId());
        if (request.substituteCoachId() != null) {
            userIdsToLock.add(request.substituteCoachId());
        }
        lockUserRows(userIdsToLock);
        Room lockedRoom = roomRepository.findByIdForUpdateAndDeletedAtIsNull(request.roomId())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active room not found"));
        ClassSession session = sessionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", id));
        List<ClassBooking> confirmedBookings = lockConfirmedBookings(id);
        if (!snapshotSportClassId.equals(session.getSportClass().getId())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class session changed concurrently; retry the update");
        }
        if (confirmedBookings.stream().anyMatch(b -> !lockedMemberIds.contains(b.getMember().getId()))) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "A booking changed while the session was being updated; retry the schedule change"
            );
        }
        if (!Boolean.TRUE.equals(sportClass.getIsActive())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Active sport class not found");
        }
        LocalDateTime existingSessionStart = LocalDateTime.of(session.getSessionDate(), session.getStartTime());
        if (!existingSessionStart.isAfter(LocalDateTime.now(centerZone))) {
            throw new BusinessException(HttpStatus.CONFLICT, "Past or started class sessions cannot be updated");
        }
        LocalDateTime requestedSessionStart = LocalDateTime.of(request.sessionDate(), request.startTime());
        if (!requestedSessionStart.isAfter(LocalDateTime.now(centerZone))) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class sessions cannot be moved to the past");
        }
        if (session.getStatus() == ClassSessionStatus.CANCELLED
                && request.status() != null
                && request.status() != ClassSessionStatus.CANCELLED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Cancelled class sessions cannot be reopened");
        }

        Room room = lockedRoom;
        if (!Boolean.TRUE.equals(room.getIsActive())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Active room not found");
        }
        User coach = requireActiveCoach(request.coachId(), "Primary coach");
        User subCoach = request.substituteCoachId() != null
                ? requireActiveCoach(request.substituteCoachId(), "Substitute coach")
                : null;
        if (subCoach != null && Objects.equals(subCoach.getId(), coach.getId())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Substitute coach must differ from primary coach");
        }

        int capacity = resolveCapacity(request.capacity(), sportClass, room);
        if (capacity < session.getCurrentBookings()) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Capacity cannot be less than current confirmed bookings (" + session.getCurrentBookings() + ")"
            );
        }

        if (sessionRepository.existsBySportClassIdAndSessionDateAndStartTimeAndDeletedAtIsNullAndIdNot(
                sportClass.getId(), request.sessionDate(), request.startTime(), id)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Another session for this class at the same date and start time already exists"
            );
        }

        ClassSessionStatus previousStatus = session.getStatus();
        ClassSessionStatus nextStatus = request.status() != null ? request.status() : previousStatus;
        if (nextStatus != ClassSessionStatus.CANCELLED) {
            for (ClassBooking booking : confirmedBookings) {
                Long memberId = booking.getMember().getId();
                if (ptBookingRepository != null && ptBookingRepository.existsMemberOverlap(
                        memberId,
                        request.sessionDate(),
                        request.startTime(),
                        request.endTime(),
                        PtBookingStatus.CANCELLED
                )) {
                    throw new BusinessException(
                            HttpStatus.CONFLICT,
                            "A member booked in this session has an overlapping PT appointment"
                    );
                }
                if (bookingRepository.existsMemberSessionOverlap(
                        memberId,
                        request.sessionDate(),
                        request.startTime(),
                        request.endTime(),
                        BookingStatus.CONFIRMED,
                        ClassSessionStatus.CANCELLED,
                        id
                )) {
                    throw new BusinessException(
                            HttpStatus.CONFLICT,
                            "A member booked in this session has another overlapping class booking"
                    );
                }
            }
            assertNoScheduleConflicts(
                    room.getId(), coach.getId(), subCoach != null ? subCoach.getId() : null,
                    request.sessionDate(), request.startTime(), request.endTime(), id
            );
        }

        boolean scheduleChanged = !Objects.equals(session.getSessionDate(), request.sessionDate())
                || !Objects.equals(session.getStartTime(), request.startTime())
                || !Objects.equals(session.getEndTime(), request.endTime())
                || !Objects.equals(session.getRoom().getId(), room.getId());

        if (scheduleChanged && attendanceRepository != null && attendanceRepository.existsByClassSessionId(id)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "A class session with recorded attendance cannot be rescheduled"
            );
        }
        if (scheduleChanged && nextStatus == ClassSessionStatus.SCHEDULED) {
            for (ClassBooking booking : confirmedBookings) {
                MemberSubscription subscription = booking.getSubscription();
                if (subscription != null
                        && (request.sessionDate().isBefore(subscription.getStartDate())
                        || request.sessionDate().isAfter(subscription.getEndDate()))) {
                    throw new BusinessException(
                            HttpStatus.CONFLICT,
                            "The new session date is outside a confirmed member's subscription period"
                    );
                }
            }
        }

        session.setSportClass(sportClass);
        session.setCoach(coach);
        session.setSubstituteCoach(subCoach);
        session.setRoom(room);
        session.setSessionDate(request.sessionDate());
        session.setStartTime(request.startTime());
        session.setEndTime(request.endTime());
        session.setCapacity(capacity);
        session.setStatus(nextStatus);

        ClassSession saved = sessionRepository.save(session);
        if (previousStatus != ClassSessionStatus.CANCELLED && nextStatus == ClassSessionStatus.CANCELLED) {
            cancelConfirmedBookingsForSession(saved, actorId, "Class session cancelled");
        } else if (scheduleChanged && nextStatus == ClassSessionStatus.SCHEDULED) {
            notifyConfirmedMembers(
                    saved,
                    NotificationType.CLASS_RESCHEDULED,
                    "Class session rescheduled",
                    saved.getSportClass().getName() + " has been updated to "
                            + saved.getSessionDate() + " " + saved.getStartTime() + "-" + saved.getEndTime()
                            + " in " + saved.getRoom().getName() + "."
            );
        }
        return ClassSessionResponse.from(saved);
    }

    @Transactional
    public void delete(Long id, Long actorId) {
        lockConfirmedBookings(id);
        ClassSession session = sessionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", id));
        LocalDateTime sessionStart = LocalDateTime.of(session.getSessionDate(), session.getStartTime());
        if (session.getStatus() == ClassSessionStatus.COMPLETED
                || !sessionStart.isAfter(LocalDateTime.now(centerZone))
                || (attendanceRepository != null && attendanceRepository.existsByClassSessionId(id))) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Past, started, or completed class sessions cannot be deleted"
            );
        }
        session.setStatus(ClassSessionStatus.CANCELLED);
        cancelConfirmedBookingsForSession(session, actorId, "Class session deleted");
        session.softDelete(Instant.now());
        sessionRepository.save(session);
    }

    @Transactional
    public int cancelFutureSessionsForRule(Long ruleId, Long actorId) {
        LocalDateTime now = LocalDateTime.now(centerZone);
        List<Long> sessionIds = sessionRepository.findUpcomingSessionIdsByScheduleRule(
                ruleId,
                ClassSessionStatus.SCHEDULED,
                now.toLocalDate()
        );
        int cancelledCount = 0;
        for (Long sessionId : sessionIds) {
            ClassSession session = sessionRepository.findByIdForUpdate(sessionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Class session", sessionId));
            if (session.getStatus() != ClassSessionStatus.SCHEDULED
                    || !LocalDateTime.of(session.getSessionDate(), session.getStartTime()).isAfter(now)) {
                continue;
            }
            session.setStatus(ClassSessionStatus.CANCELLED);
            sessionRepository.save(session);
            cancelConfirmedBookingsForSession(session, actorId, "Recurring class schedule stopped");
            cancelledCount++;
        }
        return cancelledCount;
    }

    void assertNoScheduleConflicts(
            Long roomId,
            Long coachId,
            Long subCoachId,
            LocalDate sessionDate,
            LocalTime startTime,
            LocalTime endTime,
            Long excludeSessionId) {
        if (sessionRepository.existsRoomOverlap(
                roomId, sessionDate, startTime, endTime, excludeSessionId, ClassSessionStatus.CANCELLED)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Room has an overlapping class session");
        }
        if (sessionRepository.existsCoachOverlap(
                coachId, sessionDate, startTime, endTime, excludeSessionId, ClassSessionStatus.CANCELLED)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Primary coach has an overlapping class session");
        }
        if (ptBookingRepository != null && ptBookingRepository.existsCoachOverlap(
                coachId, sessionDate, startTime, endTime, PtBookingStatus.CANCELLED)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Primary coach has an overlapping PT session");
        }
        if (subCoachId != null && sessionRepository.existsCoachOverlap(
                subCoachId, sessionDate, startTime, endTime, excludeSessionId, ClassSessionStatus.CANCELLED)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Substitute coach has an overlapping class session");
        }
        if (subCoachId != null && ptBookingRepository != null && ptBookingRepository.existsCoachOverlap(
                subCoachId, sessionDate, startTime, endTime, PtBookingStatus.CANCELLED)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Substitute coach has an overlapping PT session");
        }
    }

    private void cancelConfirmedBookingsForSession(ClassSession session, Long actorId, String reason) {
        User actor = actorId != null
                ? userRepository.findByIdAndDeletedAtIsNull(actorId)
                        .orElseThrow(() -> new ResourceNotFoundException("User", actorId))
                : null;
        List<ClassBooking> bookings = bookingRepository.findByClassSessionIdAndStatusAndDeletedAtIsNull(
                        session.getId(), BookingStatus.CONFIRMED
                ).stream()
                .sorted(Comparator.comparing(ClassBooking::getId))
                .map(booking -> bookingRepository.findByIdForUpdate(booking.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Booking", booking.getId())))
                .filter(booking -> booking.getStatus() == BookingStatus.CONFIRMED)
                .toList();
        Map<Long, MemberSubscription> subscriptions = new TreeMap<>();
        bookings.stream()
                .filter(booking -> booking.getCreditStatus() == BookingCreditStatus.DEDUCTED)
                .map(booking -> booking.getSubscription().getId())
                .distinct()
                .sorted()
                .forEach(subscriptionId -> subscriptions.put(
                        subscriptionId,
                        subscriptionRepository.findByIdForUpdate(subscriptionId)
                                .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId))
                ));
        Instant now = Instant.now();
        for (ClassBooking booking : bookings) {
            booking.setStatus(BookingStatus.CANCELLED);
            booking.setCancelledAt(now);
            booking.setCancelledBy(actor);
            booking.setCancellationReason(reason);
            if (booking.getCreditStatus() == BookingCreditStatus.DEDUCTED) {
                MemberSubscription sub = subscriptions.get(booking.getSubscription().getId());
                if (sub.getRemainingSessions() != null) {
                    sub.setRemainingSessions(sub.getRemainingSessions() + 1);
                    subscriptionRepository.save(sub);
                }
                booking.setCreditStatus(BookingCreditStatus.REFUNDED);
            }
            bookingRepository.save(booking);
            notificationService.create(
                    booking.getMember().getId(),
                    NotificationType.CLASS_CANCELLED,
                    "Class session cancelled",
                    "Your booked session for " + session.getSportClass().getName()
                            + " on " + session.getSessionDate() + " was cancelled."
            );
        }
        session.setCurrentBookings(0);
        sessionRepository.save(session);
    }

    private void notifyConfirmedMembers(
            ClassSession session,
            NotificationType type,
            String title,
            String content) {
        bookingRepository.findByClassSessionIdAndStatusAndDeletedAtIsNull(session.getId(), BookingStatus.CONFIRMED)
                .forEach(b -> notificationService.create(b.getMember().getId(), type, title, content));
    }

    private int resolveCapacity(Integer requestedCapacity, SportClass sportClass, Room room) {
        int maxCapacity = Math.min(sportClass.getMaxCapacity(), room.getCapacity());
        int capacity = requestedCapacity != null ? requestedCapacity : maxCapacity;
        if (capacity <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Session capacity must be positive");
        }
        if (capacity > maxCapacity) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "Session capacity (" + capacity + ") cannot exceed class/room limit (" + maxCapacity + ")"
            );
        }
        return capacity;
    }

    private User requireActiveCoach(Long coachId, String label) {
        return userRepository.findByIdAndDeletedAtIsNull(coachId)
                .filter(u -> u.getRole() == UserRole.COACH && u.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, label + " must be an active coach"));
    }

    private void lockUserRows(List<Long> userIds) {
        userIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .forEach(userId -> userRepository.findByIdForUpdateAndDeletedAtIsNull(userId)
                        .orElseThrow(() -> new ResourceNotFoundException("User", userId)));
    }

    private List<ClassBooking> lockConfirmedBookings(Long sessionId) {
        List<Long> bookingIds = bookingRepository
                .findByClassSessionIdAndStatusAndDeletedAtIsNull(sessionId, BookingStatus.CONFIRMED)
                .stream()
                .map(ClassBooking::getId)
                .sorted()
                .toList();
        return bookingIds.stream()
                .map(id -> bookingRepository.findByIdForUpdate(id).orElse(null))
                .filter(Objects::nonNull)
                .filter(booking -> booking.getStatus() == BookingStatus.CONFIRMED)
                .toList();
    }

    private ClassSession requireSession(Long id) {
        return sessionRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", id));
    }

    private void validateTimeRange(LocalTime startTime, LocalTime endTime) {
        if (!endTime.isAfter(startTime)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endTime must be after startTime");
        }
    }
}
