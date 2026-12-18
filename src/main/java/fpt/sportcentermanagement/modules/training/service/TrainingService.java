package fpt.sportcentermanagement.modules.training.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.enums.TrainingAssignmentStatus;
import fpt.sportcentermanagement.common.enums.TrainingPlanStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.entity.ClassSession;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.training.dto.CreateTrainingAssignmentRequest;
import fpt.sportcentermanagement.modules.training.dto.CreateTrainingRecordRequest;
import fpt.sportcentermanagement.modules.training.dto.TrainingAssignmentResponse;
import fpt.sportcentermanagement.modules.training.dto.TrainingMemberOptionResponse;
import fpt.sportcentermanagement.modules.training.dto.TrainingPlanRequest;
import fpt.sportcentermanagement.modules.training.dto.TrainingPlanResponse;
import fpt.sportcentermanagement.modules.training.dto.TrainingRecordResponse;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlan;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlanAssignment;
import fpt.sportcentermanagement.modules.training.entity.TrainingRecord;
import fpt.sportcentermanagement.modules.training.repository.TrainingPlanAssignmentRepository;
import fpt.sportcentermanagement.modules.training.repository.TrainingPlanRepository;
import fpt.sportcentermanagement.modules.training.repository.TrainingRecordRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service
public class TrainingService {

    private final TrainingPlanRepository planRepository;
    private final TrainingPlanAssignmentRepository assignmentRepository;
    private final TrainingRecordRepository recordRepository;
    private final UserRepository userRepository;
    private final SportClassRepository sportClassRepository;
    private final ClassSessionRepository sessionRepository;
    private final ClassBookingRepository bookingRepository;

    public TrainingService(
            TrainingPlanRepository planRepository,
            TrainingPlanAssignmentRepository assignmentRepository,
            TrainingRecordRepository recordRepository,
            UserRepository userRepository,
            SportClassRepository sportClassRepository,
            ClassSessionRepository sessionRepository,
            ClassBookingRepository bookingRepository) {
        this.planRepository = planRepository;
        this.assignmentRepository = assignmentRepository;
        this.recordRepository = recordRepository;
        this.userRepository = userRepository;
        this.sportClassRepository = sportClassRepository;
        this.sessionRepository = sessionRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional(readOnly = true)
    public List<TrainingMemberOptionResponse> listSelectableMembers(Long coachId, Long sportClassId) {
        getCoach(coachId);
        if (sportClassId != null) {
            getSportClass(sportClassId);
            if (!sessionRepository.hasCoachForSportClass(sportClassId, coachId)) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "Coach is not assigned to the target sport class");
            }
            return bookingRepository.findDistinctMembersBySportClassAndStatus(sportClassId, BookingStatus.CONFIRMED)
                    .stream()
                    .map(TrainingMemberOptionResponse::from)
                    .toList();
        }
        return userRepository.findByRoleAndAccountStatusAndDeletedAtIsNull(UserRole.MEMBER, AccountStatus.ACTIVE)
                .stream()
                .sorted(Comparator
                        .comparing((User u) -> u.getFullName() == null ? "" : u.getFullName(), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(User::getId))
                .map(TrainingMemberOptionResponse::from)
                .toList();
    }

    @Transactional
    public TrainingPlanResponse createPlan(Long coachId, TrainingPlanRequest request) {
        User coach = getCoach(coachId);
        validateTarget(request.memberId(), request.sportClassId());
        validateDates(request.startDate(), request.endDate());
        if (request.sportClassId() != null) {
            getSportClass(request.sportClassId());
            if (!sessionRepository.hasCoachForSportClass(request.sportClassId(), coachId)) {
                throw new BusinessException(HttpStatus.FORBIDDEN, "Coach is not assigned to the target sport class");
            }
        }

        TrainingPlan plan = new TrainingPlan();
        plan.setCoach(coach);
        plan.setCreatedBy(coach);
        applyPlanFields(plan, request);
        plan.setStatus(TrainingPlanStatus.DRAFT);
        return TrainingPlanResponse.from(planRepository.save(plan));
    }

    @Transactional
    public TrainingPlanResponse updatePlan(Long coachId, Long planId, TrainingPlanRequest request) {
        TrainingPlan plan = getCoachPlan(coachId, planId);
        validateTarget(request.memberId(), request.sportClassId());
        validateDates(request.startDate(), request.endDate());
        boolean targetChanged = !java.util.Objects.equals(
                plan.getMember() == null ? null : plan.getMember().getId(), request.memberId())
                || !java.util.Objects.equals(
                plan.getSportClass() == null ? null : plan.getSportClass().getId(), request.sportClassId());
        if (targetChanged) {
            throw new BusinessException(HttpStatus.CONFLICT, "A training plan target cannot be changed after creation");
        }
        if (plan.getStatus() == TrainingPlanStatus.ARCHIVED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Archived training plans cannot be edited");
        }
        applyPlanFields(plan, request);
        return TrainingPlanResponse.from(planRepository.save(plan));
    }

    @Transactional
    public TrainingPlanResponse updatePlanStatus(Long coachId, Long planId, TrainingPlanStatus newStatus) {
        TrainingPlan plan = getCoachPlan(coachId, planId);
        if (!isAllowedPlanTransition(plan.getStatus(), newStatus)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Training plan cannot transition from " + plan.getStatus() + " to " + newStatus
            );
        }
        plan.setStatus(newStatus);
        return TrainingPlanResponse.from(planRepository.save(plan));
    }

    @Transactional
    public void archivePlan(Long coachId, Long planId) {
        TrainingPlan plan = getCoachPlan(coachId, planId);
        plan.setStatus(TrainingPlanStatus.ARCHIVED);
        plan.softDelete(Instant.now());
        planRepository.save(plan);
    }

    @Transactional(readOnly = true)
    public List<TrainingPlanResponse> listPlansForCoach(Long coachId) {
        return planRepository.findByCoachIdAndDeletedAtIsNullOrderByCreatedAtDesc(coachId).stream()
                .map(TrainingPlanResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TrainingPlanResponse> listPlansForMember(Long memberId) {
        return planRepository.findVisibleToMember(
                        memberId,
                        List.of(TrainingPlanStatus.ACTIVE, TrainingPlanStatus.COMPLETED),
                        BookingStatus.CONFIRMED
                ).stream()
                .map(TrainingPlanResponse::from)
                .toList();
    }

    @Transactional
    public TrainingAssignmentResponse createAssignment(
            Long coachId,
            Long planId,
            CreateTrainingAssignmentRequest request) {
        TrainingPlan plan = getCoachPlan(coachId, planId);
        if (plan.getStatus() == TrainingPlanStatus.ARCHIVED
                || plan.getStatus() == TrainingPlanStatus.COMPLETED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Assignments cannot be added to a completed plan");
        }
        User member = resolveAssignmentMember(plan, request.memberId());
        TrainingPlanAssignment assignment = new TrainingPlanAssignment();
        assignment.setTrainingPlan(plan);
        assignment.setMember(member);
        assignment.setTitle(request.title().trim());
        assignment.setDescription(request.description());
        assignment.setDueDate(request.dueDate());
        assignment.setStatus(TrainingAssignmentStatus.ASSIGNED);
        return TrainingAssignmentResponse.from(assignmentRepository.save(assignment));
    }

    @Transactional
    public TrainingAssignmentResponse updateAssignmentStatus(
            Long actorId,
            UserRole actorRole,
            Long assignmentId,
            TrainingAssignmentStatus status) {
        TrainingPlanAssignment assignment = findAssignmentForActor(actorId, actorRole, assignmentId);
        if (actorRole == UserRole.MEMBER) {
            if (assignment.getTrainingPlan().getStatus() != TrainingPlanStatus.ACTIVE) {
                throw new BusinessException(HttpStatus.CONFLICT, "Only active plan assignments can be updated");
            }
            if (!isAllowedMemberAssignmentTransition(assignment.getStatus(), status)) {
                throw new BusinessException(HttpStatus.CONFLICT, "Assignment progress cannot move backwards");
            }
        }
        assignment.setStatus(status);
        assignment.setCompletedAt(status == TrainingAssignmentStatus.COMPLETED ? Instant.now() : null);
        return TrainingAssignmentResponse.from(assignmentRepository.save(assignment));
    }

    @Transactional(readOnly = true)
    public List<TrainingAssignmentResponse> listAssignmentsForMember(Long memberId) {
        return assignmentRepository.findByMemberIdOrderByDueDateAsc(memberId).stream()
                .filter(assignment -> assignment.getTrainingPlan().getDeletedAt() == null
                        && (assignment.getTrainingPlan().getStatus() == TrainingPlanStatus.ACTIVE
                        || assignment.getTrainingPlan().getStatus() == TrainingPlanStatus.COMPLETED))
                .map(TrainingAssignmentResponse::from)
                .toList();
    }

    @Transactional
    public TrainingRecordResponse createRecord(
            Long coachId,
            Long planId,
            CreateTrainingRecordRequest request) {
        TrainingPlan plan = getCoachPlan(coachId, planId);
        if (plan.getStatus() != TrainingPlanStatus.ACTIVE
                && plan.getStatus() != TrainingPlanStatus.COMPLETED) {
            throw new BusinessException(HttpStatus.CONFLICT, "Records require an active or completed training plan");
        }
        User member = getMember(request.memberId());
        ensurePlanIncludesMember(plan, member);
        ClassSession session = null;
        if (request.classSessionId() != null) {
            session = sessionRepository.findByIdAndDeletedAtIsNull(request.classSessionId())
                    .orElseThrow(() -> new ResourceNotFoundException("Class session", request.classSessionId()));
            if (plan.getSportClass() == null
                    || !session.getSportClass().getId().equals(plan.getSportClass().getId())) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "Session does not belong to this training plan");
            }
        }

        TrainingRecord record = new TrainingRecord();
        record.setTrainingPlan(plan);
        record.setMember(member);
        record.setCoach(plan.getCoach());
        record.setClassSession(session);
        record.setResult(request.result());
        record.setCoachComment(request.coachComment());
        record.setProgressNote(request.progressNote());
        return TrainingRecordResponse.from(recordRepository.save(record));
    }

    @Transactional(readOnly = true)
    public List<TrainingRecordResponse> listRecordsForMember(Long memberId) {
        return recordRepository.findByMemberIdOrderByUpdatedAtDesc(memberId).stream()
                .map(TrainingRecordResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TrainingRecordResponse> listRecordsForCoach(Long coachId) {
        return recordRepository.findByCoachIdOrderByUpdatedAtDesc(coachId).stream()
                .map(TrainingRecordResponse::from)
                .toList();
    }

    private void applyPlanFields(TrainingPlan plan, TrainingPlanRequest request) {
        plan.setMember(request.memberId() == null ? null : getMember(request.memberId()));
        plan.setSportClass(request.sportClassId() == null ? null : getSportClass(request.sportClassId()));
        plan.setTitle(request.title().trim());
        plan.setDescription(request.description());
        plan.setGoal(request.goal());
        plan.setStartDate(request.startDate());
        plan.setEndDate(request.endDate());
    }

    private void validateTarget(Long memberId, Long sportClassId) {
        if ((memberId == null) == (sportClassId == null)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Specify exactly one member or sport class target");
        }
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Training plan end date must not precede its start date");
        }
    }

    private User getCoach(Long coachId) {
        return userRepository.findByIdAndDeletedAtIsNull(coachId)
                .filter(user -> user.getRole() == UserRole.COACH)
                .orElseThrow(() -> new ResourceNotFoundException("Coach", coachId));
    }

    private User getMember(Long memberId) {
        return userRepository.findByIdAndDeletedAtIsNull(memberId)
                .filter(user -> user.getRole() == UserRole.MEMBER)
                .orElseThrow(() -> new ResourceNotFoundException("Member", memberId));
    }

    private SportClass getSportClass(Long sportClassId) {
        return sportClassRepository.findById(sportClassId)
                .filter(sportClass -> sportClass.getDeletedAt() == null
                        && Boolean.TRUE.equals(sportClass.getIsActive()))
                .orElseThrow(() -> new ResourceNotFoundException("Active sport class", sportClassId));
    }

    private TrainingPlan getCoachPlan(Long coachId, Long planId) {
        getCoach(coachId);
        return planRepository.findByIdAndCoachIdAndDeletedAtIsNull(planId, coachId)
                .orElseThrow(() -> new ResourceNotFoundException("Training plan", planId));
    }

    private User resolveAssignmentMember(TrainingPlan plan, Long requestedMemberId) {
        Long targetMemberId = plan.getMember() == null ? requestedMemberId : plan.getMember().getId();
        if (targetMemberId == null || (requestedMemberId != null && !requestedMemberId.equals(targetMemberId))) {
            throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "Class training plan assignments must specify a member enrolled in that class"
            );
        }
        User member = getMember(targetMemberId);
        ensurePlanIncludesMember(plan, member);
        return member;
    }

    private void ensurePlanIncludesMember(TrainingPlan plan, User member) {
        if (plan.getMember() != null && !plan.getMember().getId().equals(member.getId())) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Member is not assigned to this training plan");
        }
        if (plan.getSportClass() != null && !bookingRepository.hasActiveBookingForClass(
                plan.getSportClass().getId(),
                member.getId(),
                BookingStatus.CONFIRMED
        )) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Member is not enrolled in the target sport class");
        }
    }

    private TrainingPlanAssignment findAssignmentForActor(Long actorId, UserRole role, Long assignmentId) {
        if (role == UserRole.MEMBER) {
            return assignmentRepository.findByIdAndMemberId(assignmentId, actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("Training assignment", assignmentId));
        }
        if (role == UserRole.COACH) {
            return assignmentRepository.findByIdAndTrainingPlanCoachId(assignmentId, actorId)
                    .orElseThrow(() -> new ResourceNotFoundException("Training assignment", assignmentId));
        }
        throw new BusinessException(HttpStatus.FORBIDDEN, "You cannot update this training assignment");
    }

    private boolean isAllowedPlanTransition(TrainingPlanStatus current, TrainingPlanStatus target) {
        return (current == TrainingPlanStatus.DRAFT
                && (target == TrainingPlanStatus.ACTIVE || target == TrainingPlanStatus.ARCHIVED))
                || (current == TrainingPlanStatus.ACTIVE
                && (target == TrainingPlanStatus.COMPLETED || target == TrainingPlanStatus.ARCHIVED))
                || (current == TrainingPlanStatus.COMPLETED && target == TrainingPlanStatus.ARCHIVED);
    }

    private boolean isAllowedMemberAssignmentTransition(
            TrainingAssignmentStatus current,
            TrainingAssignmentStatus target) {
        return current == target
                || (current == TrainingAssignmentStatus.ASSIGNED
                && (target == TrainingAssignmentStatus.IN_PROGRESS || target == TrainingAssignmentStatus.COMPLETED))
                || (current == TrainingAssignmentStatus.IN_PROGRESS
                && target == TrainingAssignmentStatus.COMPLETED);
    }
}
