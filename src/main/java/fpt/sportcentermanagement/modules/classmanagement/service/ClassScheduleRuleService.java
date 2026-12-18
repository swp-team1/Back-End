package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassScheduleRuleRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassScheduleRuleResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionResponse;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassScheduleRuleRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
public class ClassScheduleRuleService {

    private final ClassScheduleRuleRepository ruleRepository;
    private final SportClassRepository sportClassRepository;
    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final ClassSessionRepository sessionRepository;
    private final ClassSessionService classSessionService;
    private final ZoneId centerZone;

    public ClassScheduleRuleService(
            ClassScheduleRuleRepository ruleRepository,
            SportClassRepository sportClassRepository,
            UserRepository userRepository,
            RoomRepository roomRepository,
            ClassSessionRepository sessionRepository,
            ClassSessionService classSessionService) {
        this(ruleRepository, sportClassRepository, userRepository, roomRepository, sessionRepository,
                classSessionService, "Asia/Ho_Chi_Minh");
    }

    @Autowired
    public ClassScheduleRuleService(
            ClassScheduleRuleRepository ruleRepository,
            SportClassRepository sportClassRepository,
            UserRepository userRepository,
            RoomRepository roomRepository,
            ClassSessionRepository sessionRepository,
            ClassSessionService classSessionService,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.ruleRepository = ruleRepository;
        this.sportClassRepository = sportClassRepository;
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.sessionRepository = sessionRepository;
        this.classSessionService = classSessionService;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public List<ClassScheduleRuleResponse> list(Long sportClassId) {
        List<ClassScheduleRule> rules = sportClassId != null
                ? ruleRepository.findBySportClassIdAndDeletedAtIsNullOrderByIdDesc(sportClassId)
                : ruleRepository.findByDeletedAtIsNullOrderByIdDesc();
        return rules.stream().map(ClassScheduleRuleResponse::from).toList();
    }

    @Transactional
    public ClassScheduleRuleResponse create(ClassScheduleRuleRequest request) {
        validateRequest(request);
        SportClass sportClass = sportClassRepository.findByIdAndDeletedAtIsNull(request.sportClassId())
                .filter(sc -> Boolean.TRUE.equals(sc.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active sport class not found"));
        User coach = userRepository.findByIdAndDeletedAtIsNull(request.coachId())
                .filter(u -> u.getRole() == UserRole.COACH && u.getAccountStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active coach not found"));
        Room room = roomRepository.findByIdAndDeletedAtIsNull(request.roomId())
                .filter(r -> Boolean.TRUE.equals(r.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active room not found"));

        ClassScheduleRule rule = new ClassScheduleRule();
        rule.setSportClass(sportClass);
        rule.setDayOfWeek(request.dayOfWeek());
        rule.setStartTime(request.startTime());
        rule.setEndTime(request.endTime());
        rule.setEffectiveFrom(request.effectiveFrom());
        rule.setEffectiveUntil(request.effectiveUntil());
        rule.setCoach(coach);
        rule.setRoom(room);
        rule.setIsActive(request.isActive() != null ? request.isActive() : Boolean.TRUE);
        return ClassScheduleRuleResponse.from(ruleRepository.save(rule));
    }

    @Transactional
    public void delete(Long ruleId, Long actorId) {
        ClassScheduleRule rule = ruleRepository.findByIdForUpdateAndDeletedAtIsNull(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException("Class schedule rule", ruleId));
        rule.setIsActive(Boolean.FALSE);
        rule.softDelete(Instant.now());
        ruleRepository.save(rule);
        classSessionService.cancelFutureSessionsForRule(ruleId, actorId);
    }

    @Transactional
    public List<ClassSessionResponse> generateSessions(Long ruleId, LocalDate fromDate, LocalDate toDate) {
        ClassScheduleRule rule = ruleRepository.findByIdForUpdateAndDeletedAtIsNull(ruleId)
                .filter(r -> Boolean.TRUE.equals(r.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active schedule rule not found"));
        User coach = userRepository.findByIdForUpdateAndDeletedAtIsNull(rule.getCoach().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Coach", rule.getCoach().getId()));
        Room room = roomRepository.findByIdForUpdateAndDeletedAtIsNull(rule.getRoom().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Room", rule.getRoom().getId()));
        if (fromDate == null || toDate == null || toDate.isBefore(fromDate)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Valid fromDate and toDate are required");
        }
        if (toDate.isAfter(fromDate.plusDays(90))) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Generation window cannot exceed 90 days");
        }
        LocalDateTime now = LocalDateTime.now(centerZone);
        if (toDate.isBefore(now.toLocalDate())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "toDate must not be in the past");
        }
        LocalDate effectiveStart = fromDate.isBefore(rule.getEffectiveFrom()) ? rule.getEffectiveFrom() : fromDate;
        LocalDate effectiveEnd = rule.getEffectiveUntil() != null && toDate.isAfter(rule.getEffectiveUntil())
                ? rule.getEffectiveUntil()
                : toDate;

        List<ClassSessionResponse> generated = new ArrayList<>();
        SportClass sportClass = sportClassRepository.findByIdForUpdateAndDeletedAtIsNull(
                        rule.getSportClass().getId()
                )
                .orElseThrow(() -> new ResourceNotFoundException("Sport class", rule.getSportClass().getId()));
        int capacity = Math.min(sportClass.getMaxCapacity(), room.getCapacity());
        for (LocalDate date = effectiveStart; !date.isAfter(effectiveEnd); date = date.plusDays(1)) {
            if (date.getDayOfWeek() != rule.getDayOfWeek()) {
                continue;
            }
            if (!LocalDateTime.of(date, rule.getStartTime()).isAfter(now)) {
                continue;
            }
            if (sessionRepository.existsBySportClassIdAndSessionDateAndStartTimeAndDeletedAtIsNull(
                    rule.getSportClass().getId(), date, rule.getStartTime())) {
                continue;
            }
            classSessionService.assertNoScheduleConflicts(
                    room.getId(), coach.getId(), null,
                    date, rule.getStartTime(), rule.getEndTime(), null
            );
            ClassSession session = new ClassSession();
            session.setSportClass(sportClass);
            session.setScheduleRule(rule);
            session.setCoach(coach);
            session.setRoom(room);
            session.setSessionDate(date);
            session.setStartTime(rule.getStartTime());
            session.setEndTime(rule.getEndTime());
            session.setCapacity(capacity);
            session.setCurrentBookings(0);
            session.setStatus(ClassSessionStatus.SCHEDULED);
            generated.add(ClassSessionResponse.from(sessionRepository.save(session)));
        }
        return generated;
    }

    private void validateRequest(ClassScheduleRuleRequest request) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "endTime must be after startTime");
        }
        if (request.effectiveUntil() != null && request.effectiveUntil().isBefore(request.effectiveFrom())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "effectiveUntil must be on or after effectiveFrom");
        }
    }
}
