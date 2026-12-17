package fpt.sportcentermanagement.modules.user.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.common.response.PagedResponse;
import fpt.sportcentermanagement.modules.audit.entity.AuditLog;
import fpt.sportcentermanagement.modules.audit.repository.AuditLogRepository;
import fpt.sportcentermanagement.modules.auth.repository.RefreshTokenRepository;
import fpt.sportcentermanagement.modules.user.dto.CreateUserRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateMyProfileRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateUserRoleRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateUserStatusRequest;
import fpt.sportcentermanagement.modules.user.dto.UserDetailResponse;
import fpt.sportcentermanagement.modules.user.dto.UserSummaryResponse;
import fpt.sportcentermanagement.modules.user.entity.CoachProfile;
import fpt.sportcentermanagement.modules.user.entity.MemberProfile;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.CoachProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private MemberProfileRepository memberProfileRepository;
    @Mock private CoachProfileRepository coachProfileRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private AuditLogRepository auditLogRepository;

    private PasswordEncoder passwordEncoder;
    private UserService userService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        userService = new UserService(
                userRepository,
                memberProfileRepository,
                coachProfileRepository,
                refreshTokenRepository,
                auditLogRepository,
                passwordEncoder
        );
    }

    @Test
    void createUserEncodesPasswordCreatesRoleProfileAndWritesAuditLog() {
        User manager = user(1L, "manager@example.com", UserRole.MANAGER);
        when(userRepository.existsByEmailIgnoreCase("coach.new@example.com")).thenReturn(false);
        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(manager));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(25L);
            return u;
        });
        when(coachProfileRepository.save(any(CoachProfile.class))).thenAnswer(inv -> {
            CoachProfile p = inv.getArgument(0);
            p.setId(9L);
            return p;
        });

        CreateUserRequest request = new CreateUserRequest(
                "  Coach.New@Example.COM ",
                "StrongPass@123",
                "Coach New",
                "0909998888",
                UserRole.COACH,
                AccountStatus.ACTIVE,
                null,
                null,
                "Boxing & Muay Thai",
                "10 years coaching experience"
        );

        UserDetailResponse response = userService.createUser(1L, request);

        assertThat(response.id()).isEqualTo(25L);
        assertThat(response.email()).isEqualTo("coach.new@example.com");
        assertThat(response.role()).isEqualTo(UserRole.COACH);
        assertThat(response.coachProfile()).isNotNull();
        assertThat(response.coachProfile().specialization()).isEqualTo("Boxing & Muay Thai");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().isEmailVerified()).isTrue();

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        assertThat(auditCaptor.getValue().getAction()).isEqualTo("USER_CREATED");
        assertThat(auditCaptor.getValue().getEntityId()).isEqualTo(25L);
    }

    @Test
    void updateUserRoleWritesAuditLogAndPreventsSelfRoleChange() {
        User manager = user(1L, "manager@example.com", UserRole.MANAGER);
        User staff = user(2L, "staff@example.com", UserRole.RECEPTIONIST);

        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(manager));
        when(userRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(staff));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(coachProfileRepository.findByUserId(2L)).thenReturn(Optional.empty());

        UserDetailResponse updated = userService.updateUserRole(1L, 2L, new UpdateUserRoleRequest(UserRole.COACH));
        assertThat(updated.role()).isEqualTo(UserRole.COACH);
        assertThat(updated.memberProfile()).isNull();

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(auditCaptor.capture());
        AuditLog logEntry = auditCaptor.getValue();
        assertThat(logEntry.getAction()).isEqualTo("ROLE_CHANGE");
        assertThat(logEntry.getEntityType()).isEqualTo("User");
        assertThat(logEntry.getEntityId()).isEqualTo(2L);
        assertThat(logEntry.getOldData()).containsEntry("role", "RECEPTIONIST");
        assertThat(logEntry.getNewData()).containsEntry("role", "COACH");

        assertThatThrownBy(() -> userService.updateUserRole(1L, 1L, new UpdateUserRoleRequest(UserRole.MEMBER)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void updateUserStatusRevokesRefreshTokensWhenLockedAndAuditsChange() {
        User manager = user(1L, "manager@example.com", UserRole.MANAGER);
        User member = user(5L, "member@example.com", UserRole.MEMBER);

        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(manager));
        when(userRepository.findByIdAndDeletedAtIsNull(5L)).thenReturn(Optional.of(member));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(memberProfileRepository.findByUserId(5L)).thenReturn(Optional.empty());

        UserDetailResponse locked = userService.updateUserStatus(1L, 5L, new UpdateUserStatusRequest(AccountStatus.LOCKED));
        assertThat(locked.accountStatus()).isEqualTo(AccountStatus.LOCKED);
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(5L), any(Instant.class));
        verify(auditLogRepository).save(any(AuditLog.class));
    }

    @Test
    void softDeleteMarksDeletedAtDeactivatesAccountRevokesTokensAndPreventsSelfDelete() {
        User manager = user(1L, "manager@example.com", UserRole.MANAGER);
        User member = user(8L, "delete.me@example.com", UserRole.MEMBER);

        when(userRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(manager));
        when(userRepository.findByIdAndDeletedAtIsNull(8L)).thenReturn(Optional.of(member));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        userService.softDeleteUser(1L, 8L);

        assertThat(member.isDeleted()).isTrue();
        assertThat(member.getAccountStatus()).isEqualTo(AccountStatus.INACTIVE);
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(8L), any(Instant.class));
        verify(auditLogRepository).save(any(AuditLog.class));

        assertThatThrownBy(() -> userService.softDeleteUser(1L, 1L))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void updateMyProfileCreatesOrUpdatesMemberProfileAndReturnsDetail() {
        User member = user(3L, "member@example.com", UserRole.MEMBER);
        when(userRepository.findByIdAndDeletedAtIsNull(3L)).thenReturn(Optional.of(member));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(memberProfileRepository.findByUserId(3L)).thenReturn(Optional.empty());
        when(memberProfileRepository.save(any(MemberProfile.class))).thenAnswer(inv -> {
            MemberProfile profile = inv.getArgument(0);
            profile.setId(44L);
            return profile;
        });

        UpdateMyProfileRequest request = new UpdateMyProfileRequest(
                "Updated Name",
                "0911222333",
                "Lose 5kg",
                "INTERMEDIATE",
                null,
                null
        );

        UserDetailResponse detail = userService.updateMyProfile(3L, request);
        assertThat(detail.fullName()).isEqualTo("Updated Name");
        assertThat(detail.phone()).isEqualTo("0911222333");
        assertThat(detail.memberProfile()).isNotNull();
        assertThat(detail.memberProfile().fitnessGoal()).isEqualTo("Lose 5kg");
    }

    @Test
    void listUsersAndGetByIdThrowNotFoundWhenMissingOrDeleted() {
        User member = user(12L, "listed@example.com", UserRole.MEMBER);
        PageRequest pageable = PageRequest.of(0, 10);
        when(userRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(member), pageable, 1));

        PagedResponse<UserSummaryResponse> page = userService.listUsers(UserRole.MEMBER, null, "listed", pageable);
        assertThat(page.items()).hasSize(1);
        assertThat(page.totalElements()).isEqualTo(1L);

        when(userRepository.findByIdAndDeletedAtIsNull(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.getUserById(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private User user(Long id, String email, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setPassword("$2a$10$hash");
        user.setFullName("Name " + id);
        user.setRole(role);
        user.setAccountStatus(AccountStatus.ACTIVE);
        return user;
    }
}
