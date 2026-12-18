package fpt.sportcentermanagement.modules.pt.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.membership.service.MembershipPackageService;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityCopyRequest;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityCopyResponse;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityRequest;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityResponse;
import fpt.sportcentermanagement.modules.pt.dto.PtCoachResponse;
import fpt.sportcentermanagement.modules.pt.dto.PtSlotResponse;
import fpt.sportcentermanagement.modules.pt.entity.CoachAvailability;
import fpt.sportcentermanagement.modules.pt.repository.CoachAvailabilityRepository;
import fpt.sportcentermanagement.modules.pt.repository.PtBookingRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.CoachProfileRepository;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Coach availability windows and free-slot discovery for personal training (PT 1-1).
 */
@Service
public class PtAvailabilityService {

    static final int GRID_MINUTES = 15;

    private final CoachAvailabilityRepository availabilityRepository;
    private final UserRepository userRepository;
    private final CoachProfileRepository coachProfileRepository;
    private final ClassSessionRepository classSessionRepository;
    private final PtBookingRepository ptBookingRepository;
    private final MemberSubscriptionRepository subscriptionRepository;
    private final ZoneId centerZone;

    public PtAvailabilityService(
            CoachAvailabilityRepository availabilityRepository,
            UserRepository userRepository,
            CoachProfileRepository coachProfileRepository,
            ClassSessionRepository classSessionRepository,
            PtBookingRepository ptBookingRepository,
            MemberSubscriptionRepository subscriptionRepository,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.availabilityRepository = availabilityRepository;
        this.userRepository = userRepository;
        this.coachProfileRepository = coachProfileRepository;
        this.classSessionRepository = classSessionRepository;
        this.ptBookingRepository = ptBookingRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public List<PtCoachResponse> listCoaches() {
        List<PtCoachResponse> result = new ArrayList<>();
        for (Long coachId : availabilityRepository.findCoachIdsOfferingFrom(LocalDate.now(centerZone))) {
            userRepository.findByIdAndDeletedAtIsNull(coachId)
                    .filter(u -> u.getRole() == UserRole.COACH && u.getAccountStatus() == AccountStatus.ACTIVE)
                    .ifPresent(coach -> {
                        var profile = coachProfileRepository.findByUserId(coachId).orElse(null);
                        result.add(new PtCoachResponse(
                                coach.getId(),
                                coach.getFullName(),
                                profile != null ? profile.getSpecialization() : null,
                                profile != null ? profile.getBio() : null
                        ));
                    });
        }
        result.sort((a, b) -> a.fullName().compareToIgnoreCase(b.fullName()));
        return result;
    }

    @Transactional
    public AvailabilityResponse create(Long actorId, UserRole role, AvailabilityRequest request) {
        Long coachId = resolveCoachId(actorId, role, request.coachId());
        User coach = lockActiveCoach(coachId);
        validateWindow(request.availableDate(), request.startTime(), request.endTime());
        return AvailabilityResponse.from(saveWindow(coach, request.availableDate(), request.startTime(), request.endTime()));
    }

    @Transactional
    public AvailabilityCopyResponse copy(Long actorId, UserRole role, AvailabilityCopyRequest request) {
        Long coachId = resolveCoachId(actorId, role, request.coachId());
        User coach = lockActiveCoach(coachId);
        List<CoachAvailability> source = availabilityRepository
                .findByCoachIdAndAvailableDateAndDeletedAtIsNullOrderByStartTimeAsc(coachId, request.sourceDate());
        if (source.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Source date has no availability to copy");
        }
        List<AvailabilityResponse> created = new ArrayList<>();
        int skipped = 0;
        LocalDate today = LocalDate.now(centerZone);
        for (LocalDate target : request.targetDates().stream().distinct().toList()) {
            for (CoachAvailability window : source) {
                if (target.isBefore(today) || target.equals(request.sourceDate())
                        || overlapsExisting(coachId, target, window.getStartTime(), window.getEndTime())) {
                    skipped++;
                    continue;
                }
                created.add(AvailabilityResponse.from(
                        saveWindow(coach, target, window.getStartTime(), window.getEndTime())));
            }
        }
        return new AvailabilityCopyResponse(created, skipped);
    }

    @Transactional(readOnly = true)
    public List<AvailabilityResponse> list(
            Long actorId, UserRole role, Long coachId, LocalDate fromDate, LocalDate toDate) {
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "toDate must be on or after fromDate");
        }
        Long effectiveCoachId = role == UserRole.COACH ? actorId : coachId;
        return availabilityRepository.search(effectiveCoachId, fromDate, toDate).stream()
                .map(AvailabilityResponse::from)
                .toList();
    }

    @Transactional
    public void delete(Long actorId, UserRole role, Long availabilityId) {
        CoachAvailability availability = availabilityRepository.findByIdAndDeletedAtIsNull(availabilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Availability", availabilityId));
        Long coachId = availability.getCoach().getId();
        if (role == UserRole.COACH && !Objects.equals(coachId, actorId)) {
            throw new ResourceNotFoundException("Availability", availabilityId);
        }
        lockActiveCoach(coachId);
        if (ptBookingRepository.existsConfirmedCoachBookingWithin(
                coachId, availability.getAvailableDate(), availability.getStartTime(),
                availability.getEndTime(), PtBookingStatus.CONFIRMED)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Cancel the confirmed PT appointments in this window before removing it"
            );
        }
        availability.softDelete(Instant.now());
        availabilityRepository.save(availability);
    }

    @Transactional(readOnly = true)
    public List<PtSlotResponse> findSlots(
            Long actorId, UserRole role, Long coachId, LocalDate date, Long subscriptionId, Integer durationMinutes) {
        userRepository.findByIdAndDeletedAtIsNull(coachId)
                .filter(u -> u.getRole() == UserRole.COACH && u.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("Coach", coachId));
        int duration = resolveDuration(actorId, role, subscriptionId, durationMinutes);

        List<int[]> busy = new ArrayList<>();
        classSessionRepository.findActiveByCoachAndDate(coachId, date, ClassSessionStatus.CANCELLED)
                .forEach(s -> busy.add(new int[]{minutes(s.getStartTime()), minutes(s.getEndTime())}));
        ptBookingRepository.findActiveByCoachAndDate(coachId, date, PtBookingStatus.CANCELLED)
                .forEach(b -> busy.add(new int[]{minutes(b.getStartTime()), minutes(b.getEndTime())}));

        LocalDateTime now = LocalDateTime.now(centerZone);
        List<PtSlotResponse> slots = new ArrayList<>();
        for (int[] window : mergedWindows(coachId, date)) {
            for (int start = window[0]; start + duration <= window[1]; start += GRID_MINUTES) {
                int end = start + duration;
                LocalTime startTime = LocalTime.of(start / 60, start % 60);
                if (!LocalDateTime.of(date, startTime).isAfter(now)) {
                    continue;
                }
                final int slotStart = start;
                boolean conflict = busy.stream().anyMatch(b -> b[0] < end && b[1] > slotStart);
                if (!conflict) {
                    slots.add(new PtSlotResponse(startTime, LocalTime.of(end / 60, end % 60)));
                }
            }
        }
        return slots;
    }

    /** True when [start,end) fits entirely inside the coach's availability (adjacent windows are merged). */
    @Transactional(readOnly = true)
    public boolean isWithinAvailability(Long coachId, LocalDate date, LocalTime start, LocalTime end) {
        int s = minutes(start);
        int e = minutes(end);
        return mergedWindows(coachId, date).stream().anyMatch(w -> w[0] <= s && w[1] >= e);
    }

    static boolean isOnGrid(LocalTime time) {
        return time.getMinute() % GRID_MINUTES == 0 && time.getSecond() == 0 && time.getNano() == 0;
    }

    static int minutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    private int resolveDuration(Long actorId, UserRole role, Long subscriptionId, Integer durationMinutes) {
        if (subscriptionId != null) {
            MemberSubscription subscription = subscriptionRepository.findById(subscriptionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Subscription", subscriptionId));
            if (role == UserRole.MEMBER && !Objects.equals(subscription.getMember().getId(), actorId)) {
                throw new ResourceNotFoundException("Subscription", subscriptionId);
            }
            if (subscription.getPackageTypeAtPurchase() != PackageType.PERSONAL_TRAINING) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Subscription is not a PT package");
            }
            return subscription.getSessionDurationMinutesAtPurchase() != null
                    ? subscription.getSessionDurationMinutesAtPurchase()
                    : MembershipPackageService.DEFAULT_PT_DURATION_MINUTES;
        }
        int duration = durationMinutes != null ? durationMinutes : MembershipPackageService.DEFAULT_PT_DURATION_MINUTES;
        if (!MembershipPackageService.PT_DURATIONS.contains(duration)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "durationMinutes must be one of " + MembershipPackageService.PT_DURATIONS
            );
        }
        return duration;
    }

    private List<int[]> mergedWindows(Long coachId, LocalDate date) {
        List<int[]> merged = new ArrayList<>();
        for (CoachAvailability a : availabilityRepository
                .findByCoachIdAndAvailableDateAndDeletedAtIsNullOrderByStartTimeAsc(coachId, date)) {
            int s = minutes(a.getStartTime());
            int e = minutes(a.getEndTime());
            if (!merged.isEmpty() && merged.get(merged.size() - 1)[1] >= s) {
                int[] last = merged.get(merged.size() - 1);
                last[1] = Math.max(last[1], e);
            } else {
                merged.add(new int[]{s, e});
            }
        }
        return merged;
    }

    private CoachAvailability saveWindow(User coach, LocalDate date, LocalTime start, LocalTime end) {
        if (overlapsExisting(coach.getId(), date, start, end)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Availability overlaps an existing window");
        }
        CoachAvailability availability = new CoachAvailability();
        availability.setCoach(coach);
        availability.setAvailableDate(date);
        availability.setStartTime(start);
        availability.setEndTime(end);
        return availabilityRepository.save(availability);
    }

    private boolean overlapsExisting(Long coachId, LocalDate date, LocalTime start, LocalTime end) {
        return availabilityRepository
                .findByCoachIdAndAvailableDateAndDeletedAtIsNullOrderByStartTimeAsc(coachId, date).stream()
                .anyMatch(a -> a.getStartTime().isBefore(end) && a.getEndTime().isAfter(start));
    }

    private void validateWindow(LocalDate date, LocalTime start, LocalTime end) {
        LocalDateTime now = LocalDateTime.now(centerZone);
        if (date.isBefore(now.toLocalDate())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Availability date must not be in the past");
        }
        if (!end.isAfter(start)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endTime must be after startTime");
        }
        if (!LocalDateTime.of(date, end).isAfter(now)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Availability window must not be in the past");
        }
        if (!isOnGrid(start) || !isOnGrid(end)) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "Times must be aligned to " + GRID_MINUTES + "-minute steps"
            );
        }
    }

    private Long resolveCoachId(Long actorId, UserRole role, Long requestedCoachId) {
        if (role == UserRole.COACH) {
            if (requestedCoachId != null && !Objects.equals(requestedCoachId, actorId)) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "Coaches can only manage their own availability");
            }
            return actorId;
        }
        if (requestedCoachId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "coachId is required");
        }
        return requestedCoachId;
    }

    private User lockActiveCoach(Long coachId) {
        return userRepository.findByIdForUpdateAndDeletedAtIsNull(coachId)
                .filter(u -> u.getRole() == UserRole.COACH && u.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active coach not found"));
    }
}
