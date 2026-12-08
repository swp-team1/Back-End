package fpt.sportcentermanagement.modules.training.service;

import fpt.sportcentermanagement.common.enums.TrainingAssignmentStatus;
import fpt.sportcentermanagement.common.enums.TrainingPlanStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.booking.repository.ClassBookingRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.ClassSessionRepository;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.training.dto.TrainingPlanRequest;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlan;
import fpt.sportcentermanagement.modules.training.entity.TrainingPlanAssignment;
import fpt.sportcentermanagement.modules.training.repository.TrainingPlanAssignmentRepository;
import fpt.sportcentermanagement.modules.training.repository.TrainingPlanRepository;
import fpt.sportcentermanagement.modules.training.repository.TrainingRecordRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrainingServiceTest {

    private final TrainingPlanRepository planRepository = mock(TrainingPlanRepository.class);
    private final TrainingPlanAssignmentRepository assignmentRepository = mock(TrainingPlanAssignmentRepository.class);
    private final TrainingRecordRepository recordRepository = mock(TrainingRecordRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final SportClassRepository sportClassRepository = mock(SportClassRepository.class);
    private final ClassSessionRepository sessionRepository = mock(ClassSessionRepository.class);
    private final ClassBookingRepository bookingRepository = mock(ClassBookingRepository.class);
    private final TrainingService service = new TrainingService(
            planRepository,
            assignmentRepository,
            recordRepository,
            userRepository,
            sportClassRepository,
            sessionRepository,
            bookingRepository
    );

    @Test
    void coachCanCreateMemberTargetedDraftPlan() {
        User coach = user(1L, UserRole.COACH);
        User member = user(2L, UserRole.MEMBER);
        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(coach));
        when(userRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(member));
        when(planRepository.save(any(TrainingPlan.class))).thenAnswer(invocation -> {
            TrainingPlan plan = invocation.getArgument(0);
            plan.setId(30L);
            return plan;
        });

        var response = service.createPlan(
                1L,
                new TrainingPlanRequest(2L, null, "Strength base", null, "Strength", null, null)
        );

        assertThat(response.id()).isEqualTo(30L);
        assertThat(response.status()).isEqualTo(TrainingPlanStatus.DRAFT);
        assertThat(response.memberId()).isEqualTo(2L);
    }

    @Test
    void rejectsPlanWithoutExactlyOneTarget() {
        when(userRepository.findByIdAndDeletedAtIsNull(1L))
                .thenReturn(Optional.of(user(1L, UserRole.COACH)));

        assertThatThrownBy(() -> service.createPlan(
                1L,
                new TrainingPlanRequest(null, null, "No target", null, null, null, null)
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("exactly one");

        verify(planRepository, never()).save(any(TrainingPlan.class));
    }

    @Test
    void memberCanProgressOwnAssignmentButCannotMoveItBackwards() {
        User member = user(2L, UserRole.MEMBER);
        TrainingPlan plan = new TrainingPlan();
        plan.setStatus(TrainingPlanStatus.ACTIVE);
        TrainingPlanAssignment assignment = new TrainingPlanAssignment();
        assignment.setId(40L);
        assignment.setMember(member);
        assignment.setTrainingPlan(plan);
        assignment.setStatus(TrainingAssignmentStatus.ASSIGNED);
        when(assignmentRepository.findByIdAndMemberId(40L, 2L)).thenReturn(Optional.of(assignment));
        when(assignmentRepository.save(assignment)).thenReturn(assignment);

        var response = service.updateAssignmentStatus(
                2L,
                UserRole.MEMBER,
                40L,
                TrainingAssignmentStatus.COMPLETED
        );

        assertThat(response.status()).isEqualTo(TrainingAssignmentStatus.COMPLETED);
        assertThat(assignment.getCompletedAt()).isNotNull();

        assertThatThrownBy(() -> service.updateAssignmentStatus(
                2L,
                UserRole.MEMBER,
                40L,
                TrainingAssignmentStatus.ASSIGNED
        )).isInstanceOf(BusinessException.class)
                .hasMessageContaining("backwards");
    }

    @Test
    void coachPlanStatusFollowsAllowedLifecycle() {
        User coach = user(1L, UserRole.COACH);
        TrainingPlan plan = new TrainingPlan();
        plan.setId(30L);
        plan.setCoach(coach);
        plan.setStatus(TrainingPlanStatus.DRAFT);
        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(coach));
        when(planRepository.findByIdAndCoachIdAndDeletedAtIsNull(30L, 1L)).thenReturn(Optional.of(plan));
        when(planRepository.save(plan)).thenReturn(plan);

        var response = service.updatePlanStatus(1L, 30L, TrainingPlanStatus.ACTIVE);

        assertThat(response.status()).isEqualTo(TrainingPlanStatus.ACTIVE);
        assertThatThrownBy(() -> service.updatePlanStatus(1L, 30L, TrainingPlanStatus.DRAFT))
                .isInstanceOf(BusinessException.class);
    }

    private User user(Long id, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setRole(role);
        user.setFullName("Test user");
        return user;
    }
}
