package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BadRequestException;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassScheduleRuleRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassScheduleRuleResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.GenerateSessionsRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassResponse;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassScheduleRule;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassScheduleRuleRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.booking.service.ClassBookingService;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.discipline.repository.DisciplineRepository;
import fpt.sportcentermanagement.modules.facility.entity.Room;
import fpt.sportcentermanagement.modules.facility.repository.RoomRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
public class ClassManagementService {

    private static final long MAX_GENERATION_RANGE_DAYS = 366;

    private final SportClassRepository sportClassRepository;
    private final ClassSessionRepository classSessionRepository;
    private final ClassScheduleRuleRepository classScheduleRuleRepository;
    private final DisciplineRepository disciplineRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final ClassBookingService classBookingService;
    private final Clock clock;
    private final ZoneId centerZone;

    public ClassManagementService(
            SportClassRepository sportClassRepository,
            ClassSessionRepository classSessionRepository,
            ClassScheduleRuleRepository classScheduleRuleRepository,
            DisciplineRepository disciplineRepository,
            RoomRepository roomRepository,
            UserRepository userRepository,
            ClassBookingService classBookingService,
            Clock clock,
            @Value("${app.center.time-zone:Asia/Ho_Chi_Minh}") String centerTimeZone) {
        this.sportClassRepository = sportClassRepository;
        this.classSessionRepository = classSessionRepository;
        this.classScheduleRuleRepository = classScheduleRuleRepository;
        this.disciplineRepository = disciplineRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.classBookingService = classBookingService;
        this.clock = clock;
        this.centerZone = ZoneId.of(centerTimeZone);
    }

    @Transactional(readOnly = true)
    public List<SportClassResponse> getActiveClasses() {
        return sportClassRepository.findByIsActiveTrue().stream().map(this::toClassResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<SportClassResponse> getAllClasses() {
        return sportClassRepository.findAll().stream().map(this::toClassResponse).toList();
    }

    @Transactional
    public SportClassResponse createClass(SportClassRequest request) {
        ensureUniqueClassName(request.name(), null);
        Discipline discipline = findActiveDiscipline(request.disciplineId());

        SportClass sportClass = new SportClass();
        applyClassRequest(sportClass, request, discipline);
        return toClassResponse(sportClassRepository.save(sportClass));
    }

    @Transactional
    public SportClassResponse updateClass(Long classId, SportClassRequest request) {
        SportClass sportClass = findClass(classId);
        ensureUniqueClassName(request.name(), classId);
        Discipline discipline = findActiveDiscipline(request.disciplineId());

        applyClassRequest(sportClass, request, discipline);
        return toClassResponse(sportClassRepository.save(sportClass));
    }

    @Transactional
    public void deactivateClass(Long classId) {
        findClass(classId).setIsActive(Boolean.FALSE);
    }

    @Transactional(readOnly = true)
    public List<ClassSessionResponse> getSessions(LocalDate fromDate, LocalDate throughDate) {
        validateDateRange(fromDate, throughDate);
        return classSessionRepository
                .findBySessionDateBetweenOrderBySessionDateAscStartTimeAsc(fromDate, throughDate)
                .stream()
                .map(this::toSessionResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ClassSessionResponse> getCoachSessions(
            Long coachId,
            LocalDate fromDate,
            LocalDate throughDate) {
        validateDateRange(fromDate, throughDate);
        User coach = findCoach(coachId);
        return classSessionRepository
                .findByCoachIdAndSessionDateBetweenOrderBySessionDateAscStartTimeAsc(
                        coach.getId(),
                        fromDate,
                        throughDate
                )
                .stream()
                .map(this::toSessionResponse)
                .toList();
    }

    @Transactional
    public ClassSessionResponse createSession(ClassSessionRequest request) {
        SportClass sportClass = findActiveClass(request.sportClassId());
        User coach = findActiveCoachForScheduling(request.coachId());
        Room room = findActiveRoomForScheduling(request.roomId());
        validateTimeRange(request.startTime(), request.endTime());
        validateRoomCapacity(room, sportClass);
        validateSessionIsFuture(request.sessionDate(), request.startTime());
        ensureNoScheduleConflict(
                request.sessionDate(),
                request.startTime(),
                request.endTime(),
                coach.getId(),
                room.getId(),
                List.of()
        );

        ClassSession session = new ClassSession();
        session.setSportClass(sportClass);
        session.setCoach(coach);
        session.setRoom(room);
        session.setSessionDate(request.sessionDate());
        session.setStartTime(request.startTime());
        session.setEndTime(request.endTime());
        session.setCurrentBookings(0);
        session.setStatus(ClassSessionStatus.SCHEDULED);
        return toSessionResponse(classSessionRepository.save(session));
    }

    @Transactional
    public List<ClassSessionResponse> generateSessions(GenerateSessionsRequest request) {
        validateDateRange(request.fromDate(), request.throughDate());
        LocalDate today = LocalDate.now(clock.withZone(centerZone));
        if (request.fromDate().isBefore(today)) {
            throw new BadRequestException("Session generation cannot start in the past");
        }
        if (ChronoUnit.DAYS.between(request.fromDate(), request.throughDate()) > MAX_GENERATION_RANGE_DAYS) {
            throw new BadRequestException("Session generation range cannot exceed 366 days");
        }

        List<ClassSession> existingSessions = new ArrayList<>(
                classSessionRepository.findBySessionDateBetween(request.fromDate(), request.throughDate())
        );
        Set<String> existingRuleDates = new HashSet<>();
        for (ClassSession session : existingSessions) {
            if (session.getScheduleRule() != null) {
                existingRuleDates.add(ruleDateKey(session.getScheduleRule().getId(), session.getSessionDate()));
            }
        }

        List<ClassSession> generatedSessions = new ArrayList<>();
        List<ClassScheduleRule> activeRules = classScheduleRuleRepository.findByIsActiveTrue().stream()
                .sorted(Comparator.comparing(ClassScheduleRule::getId))
                .toList();
        for (ClassScheduleRule listedRule : activeRules) {
            ClassScheduleRule rule = classScheduleRuleRepository.findByIdForUpdate(listedRule.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Schedule rule", listedRule.getId()));
            if (!Boolean.TRUE.equals(rule.getIsActive())) {
                continue;
            }
            if (rule.getCoach() == null || rule.getRoom() == null) {
                throw new BusinessException(
                        HttpStatus.CONFLICT,
                        "Active schedule rules must have an assigned coach and room"
                );
            }

            SportClass sportClass = findActiveClass(rule.getSportClass().getId());
            User coach = findActiveCoachForScheduling(rule.getCoach().getId());
            Room room = findActiveRoomForScheduling(rule.getRoom().getId());
            validateRoomCapacity(room, sportClass);

            LocalDate from = laterDate(request.fromDate(), rule.getEffectiveFrom());
            LocalDate through = rule.getEffectiveUntil() == null
                    ? request.throughDate()
                    : earlierDate(request.throughDate(), rule.getEffectiveUntil());
            for (LocalDate date = from; !date.isAfter(through); date = date.plusDays(1)) {
                if (date.getDayOfWeek() != rule.getDayOfWeek()) {
                    continue;
                }

                String key = ruleDateKey(rule.getId(), date);
                if (existingRuleDates.contains(key)) {
                    continue;
                }
                if (classSessionRepository.existsByScheduleRuleIdAndSessionDate(rule.getId(), date)) {
                    existingRuleDates.add(key);
                    continue;
                }
                ensureNoScheduleConflict(
                        date,
                        rule.getStartTime(),
                        rule.getEndTime(),
                        coach.getId(),
                        room.getId(),
                        generatedSessions
                );

                ClassSession session = new ClassSession();
                session.setSportClass(sportClass);
                session.setScheduleRule(rule);
                session.setCoach(coach);
                session.setRoom(room);
                session.setSessionDate(date);
                session.setStartTime(rule.getStartTime());
                session.setEndTime(rule.getEndTime());
                session.setCurrentBookings(0);
                session.setStatus(ClassSessionStatus.SCHEDULED);
                generatedSessions.add(session);
                existingRuleDates.add(key);
            }
        }

        return classSessionRepository.saveAll(generatedSessions).stream()
                .map(this::toSessionResponse)
                .toList();
    }

    @Transactional
    public ClassScheduleRuleResponse createScheduleRule(ClassScheduleRuleRequest request) {
        SportClass sportClass = findActiveClass(request.sportClassId());
        User coach = findActiveCoach(request.coachId());
        Room room = findActiveRoom(request.roomId());
        validateTimeRange(request.startTime(), request.endTime());
        validateEffectiveDates(request.effectiveFrom(), request.effectiveUntil());
        validateRoomCapacity(room, sportClass);

        ClassScheduleRule rule = new ClassScheduleRule();
        rule.setSportClass(sportClass);
        rule.setDayOfWeek(request.dayOfWeek());
        rule.setStartTime(request.startTime());
        rule.setEndTime(request.endTime());
        rule.setEffectiveFrom(request.effectiveFrom());
        rule.setEffectiveUntil(request.effectiveUntil());
        rule.setCoach(coach);
        rule.setRoom(room);
        rule.setIsActive(Boolean.TRUE);
        return toScheduleRuleResponse(classScheduleRuleRepository.save(rule));
    }

    @Transactional(readOnly = true)
    public List<ClassScheduleRuleResponse> getScheduleRules(Long sportClassId) {
        List<ClassScheduleRule> rules = sportClassId == null
                ? classScheduleRuleRepository.findByIsActiveTrue()
                : classScheduleRuleRepository.findBySportClassIdAndIsActiveTrue(sportClassId);
        return rules.stream().map(this::toScheduleRuleResponse).toList();
    }

    @Transactional
    public void deactivateScheduleRule(Long ruleId) {
        ClassScheduleRule rule = classScheduleRuleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException("Schedule rule", ruleId));
        rule.setIsActive(Boolean.FALSE);
    }

    @Transactional
    public void cancelSession(Long sessionId, Long managerId) {
        ClassSession session = classSessionRepository.findByIdForUpdate(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Class session", sessionId));
        if (session.getStatus() != ClassSessionStatus.SCHEDULED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Only scheduled sessions can be cancelled");
        }
        validateSessionIsFuture(session.getSessionDate(), session.getStartTime());

        User manager = userRepository.findById(managerId)
                .orElseThrow(() -> new ResourceNotFoundException("User", managerId));
        session.setStatus(ClassSessionStatus.CANCELLED);
        classBookingService.cancelForCenterCancellation(session, manager);
        session.setCurrentBookings(0);
    }

    private SportClass findClass(Long id) {
        return sportClassRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sport class", id));
    }

    private SportClass findActiveClass(Long id) {
        SportClass sportClass = findClass(id);
        if (!Boolean.TRUE.equals(sportClass.getIsActive())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Sport class is inactive");
        }
        return sportClass;
    }

    private Discipline findActiveDiscipline(Long id) {
        Discipline discipline = disciplineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Discipline", id));
        if (!Boolean.TRUE.equals(discipline.getIsActive())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Discipline is inactive");
        }
        return discipline;
    }

    private User findCoach(Long id) {
        User coach = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Coach", id));
        if (coach.getRole() != UserRole.COACH) {
            throw new ResourceNotFoundException("Coach", id);
        }
        return coach;
    }

    private User findActiveCoach(Long id) {
        User coach = findCoach(id);
        if (coach.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.CONFLICT, "Coach account is inactive");
        }
        return coach;
    }

    private User findActiveCoachForScheduling(Long id) {
        User coach = userRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Coach", id));
        if (coach.getRole() != UserRole.COACH) {
            throw new ResourceNotFoundException("Coach", id);
        }
        if (coach.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.CONFLICT, "Coach account is inactive");
        }
        return coach;
    }

    private Room findActiveRoom(Long id) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Room", id));
        if (!Boolean.TRUE.equals(room.getIsActive())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Room is inactive");
        }
        return room;
    }

    private Room findActiveRoomForScheduling(Long id) {
        Room room = roomRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Room", id));
        if (!Boolean.TRUE.equals(room.getIsActive())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Room is inactive");
        }
        return room;
    }

    private void ensureUniqueClassName(String name, Long currentId) {
        boolean exists = currentId == null
                ? sportClassRepository.existsByNameIgnoreCase(name.trim())
                : sportClassRepository.existsByNameIgnoreCaseAndIdNot(name.trim(), currentId);
        if (exists) {
            throw new BusinessException(HttpStatus.CONFLICT, "Class name is already in use");
        }
    }

    private void applyClassRequest(SportClass sportClass, SportClassRequest request, Discipline discipline) {
        sportClass.setName(request.name().trim());
        sportClass.setDescription(request.description());
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(request.maxCapacity());
        sportClass.setIsActive(request.isActive());
    }

    private void validateRoomCapacity(Room room, SportClass sportClass) {
        if (room.getCapacity() < sportClass.getMaxCapacity()) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Room capacity is lower than the class maximum capacity"
            );
        }
    }

    private void validateTimeRange(LocalTime startTime, LocalTime endTime) {
        if (!endTime.isAfter(startTime)) {
            throw new BadRequestException("Session end time must be after start time");
        }
    }

    private void validateEffectiveDates(LocalDate from, LocalDate until) {
        if (until != null && until.isBefore(from)) {
            throw new BadRequestException("Schedule rule end date must not be before its start date");
        }
    }

    private void validateSessionIsFuture(LocalDate date, LocalTime time) {
        if (!date.atTime(time).atZone(centerZone).toInstant().isAfter(clock.instant())) {
            throw new BusinessException(HttpStatus.CONFLICT, "Session has already started");
        }
    }

    private void validateDateRange(LocalDate from, LocalDate through) {
        if (from == null || through == null || through.isBefore(from)) {
            throw new BadRequestException("A valid fromDate and throughDate range is required");
        }
        if (ChronoUnit.DAYS.between(from, through) > MAX_GENERATION_RANGE_DAYS) {
            throw new BadRequestException("Date range cannot exceed 366 days");
        }
    }

    private void ensureNoScheduleConflict(
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime,
            Long coachId,
            Long roomId,
            List<ClassSession> pendingSessions) {
        List<ClassSession> sessions = new ArrayList<>(classSessionRepository.findBySessionDateOrderByStartTimeAsc(date));
        sessions.addAll(pendingSessions);
        for (ClassSession existing : sessions) {
            if (existing.getStatus() == ClassSessionStatus.CANCELLED
                    || !startTime.isBefore(existing.getEndTime())
                    || !endTime.isAfter(existing.getStartTime())) {
                continue;
            }
            if (Objects.equals(existing.getCoach().getId(), coachId)) {
                throw new BusinessException(HttpStatus.CONFLICT, "Coach already has an overlapping session");
            }
            if (Objects.equals(existing.getRoom().getId(), roomId)) {
                throw new BusinessException(HttpStatus.CONFLICT, "Room already has an overlapping session");
            }
        }
    }

    private LocalDate laterDate(LocalDate first, LocalDate second) {
        return first.isAfter(second) ? first : second;
    }

    private LocalDate earlierDate(LocalDate first, LocalDate second) {
        return first.isBefore(second) ? first : second;
    }

    private String ruleDateKey(Long ruleId, LocalDate date) {
        return ruleId + ":" + date;
    }

    private SportClassResponse toClassResponse(SportClass sportClass) {
        return new SportClassResponse(
                sportClass.getId(),
                sportClass.getName(),
                sportClass.getDescription(),
                sportClass.getDiscipline().getId(),
                sportClass.getMaxCapacity(),
                sportClass.getIsActive()
        );
    }

    private ClassSessionResponse toSessionResponse(ClassSession session) {
        return new ClassSessionResponse(
                session.getId(),
                session.getSportClass().getId(),
                session.getCoach().getId(),
                session.getRoom().getId(),
                session.getSessionDate(),
                session.getStartTime(),
                session.getEndTime(),
                session.getCurrentBookings(),
                session.getStatus()
        );
    }

    private ClassScheduleRuleResponse toScheduleRuleResponse(ClassScheduleRule rule) {
        return new ClassScheduleRuleResponse(
                rule.getId(),
                rule.getSportClass().getId(),
                rule.getDayOfWeek(),
                rule.getStartTime(),
                rule.getEndTime(),
                rule.getEffectiveFrom(),
                rule.getEffectiveUntil(),
                rule.getCoach() == null ? null : rule.getCoach().getId(),
                rule.getRoom() == null ? null : rule.getRoom().getId(),
                rule.getIsActive()
        );
    }
}
