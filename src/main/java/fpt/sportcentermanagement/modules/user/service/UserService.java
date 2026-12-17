package fpt.sportcentermanagement.modules.user.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.common.response.PagedResponse;
import fpt.sportcentermanagement.common.util.EmailUtils;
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
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Manages user accounts, role assignments (audited), account statuses, soft deletion, and role profiles.
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final CoachProfileRepository coachProfileRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditLogRepository auditLogRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            MemberProfileRepository memberProfileRepository,
            CoachProfileRepository coachProfileRepository,
            RefreshTokenRepository refreshTokenRepository,
            AuditLogRepository auditLogRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.memberProfileRepository = memberProfileRepository;
        this.coachProfileRepository = coachProfileRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditLogRepository = auditLogRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public UserDetailResponse getCurrentUser(Long currentUserId) {
        return toDetailResponse(loadActiveUser(currentUserId));
    }

    @Transactional
    public UserDetailResponse updateMyProfile(Long currentUserId, UpdateMyProfileRequest request) {
        User user = loadActiveUser(currentUserId);
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.phone() != null) {
            user.setPhone(request.phone().isBlank() ? null : request.phone().trim());
        }
        User saved = userRepository.save(user);

        MemberProfile memberProfile = saved.getRole() == UserRole.MEMBER
                ? memberProfileRepository.findByUserId(currentUserId).orElse(null)
                : null;
        CoachProfile coachProfile = saved.getRole() == UserRole.COACH
                ? coachProfileRepository.findByUserId(currentUserId).orElse(null)
                : null;

        if (saved.getRole() == UserRole.MEMBER
                && (request.fitnessGoal() != null || request.experienceLevel() != null)) {
            memberProfile = upsertMemberProfile(saved, memberProfile, request.fitnessGoal(), request.experienceLevel());
        }
        if (saved.getRole() == UserRole.COACH
                && (request.specialization() != null || request.bio() != null)) {
            coachProfile = upsertCoachProfile(saved, coachProfile, request.specialization(), request.bio());
        }

        return UserDetailResponse.from(saved, memberProfile, coachProfile);
    }

    @Transactional(readOnly = true)
    public PagedResponse<UserSummaryResponse> listUsers(
            UserRole role,
            AccountStatus status,
            String keyword,
            Pageable pageable) {
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));
            if (role != null) {
                predicates.add(cb.equal(root.get("role"), role));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("accountStatus"), status));
            }
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("phone")), pattern)
                ));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<UserSummaryResponse> page = userRepository.findAll(spec, pageable).map(UserSummaryResponse::from);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public UserDetailResponse getUserById(Long id) {
        return toDetailResponse(loadActiveUser(id));
    }

    @Transactional
    public UserDetailResponse createUser(Long actorUserId, CreateUserRequest request) {
        String normalizedEmail = EmailUtils.normalize(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Email is already registered");
        }

        User actor = loadActiveUser(actorUserId);
        if (actor.getRole() == UserRole.RECEPTIONIST && request.role() != UserRole.MEMBER) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Receptionists can only create MEMBER accounts");
        }
        User user = new User();
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() != null ? request.phone().trim() : null);
        user.setRole(request.role());
        user.setAccountStatus(request.accountStatus() != null ? request.accountStatus() : AccountStatus.ACTIVE);
        user.setEmailVerifiedAt(Instant.now());

        User saved = userRepository.save(user);

        MemberProfile memberProfile = null;
        CoachProfile coachProfile = null;
        if (saved.getRole() == UserRole.MEMBER
                && (request.fitnessGoal() != null || request.experienceLevel() != null)) {
            memberProfile = upsertMemberProfile(saved, null, request.fitnessGoal(), request.experienceLevel());
        } else if (saved.getRole() == UserRole.COACH
                && (request.specialization() != null || request.bio() != null)) {
            coachProfile = upsertCoachProfile(saved, null, request.specialization(), request.bio());
        }

        recordAudit(actor, "USER_CREATED", saved.getId(), null, Map.of(
                "role", saved.getRole().name(),
                "accountStatus", saved.getAccountStatus().name()
        ));
        log.info("Manager userId={} created user userId={} role={}", actorUserId, saved.getId(), saved.getRole());
        return UserDetailResponse.from(saved, memberProfile, coachProfile);
    }

    @Transactional
    public UserDetailResponse updateUserRole(Long actorUserId, Long targetUserId, UpdateUserRoleRequest request) {
        assertNotSelfAction(actorUserId, targetUserId, "Cannot change your own role");

        User actor = loadActiveUser(actorUserId);
        User target = loadActiveUser(targetUserId);
        UserRole oldRole = target.getRole();
        UserRole newRole = request.role();

        if (oldRole != newRole) {
            target.setRole(newRole);
            target = userRepository.save(target);
            recordAudit(
                    actor,
                    "ROLE_CHANGE",
                    target.getId(),
                    Map.of("role", oldRole.name()),
                    Map.of("role", newRole.name())
            );
            log.info("Manager userId={} changed role for userId={} from {} to {}",
                    actorUserId, targetUserId, oldRole, newRole);
        }

        return toDetailResponse(target);
    }

    @Transactional
    public UserDetailResponse updateUserStatus(Long actorUserId, Long targetUserId, UpdateUserStatusRequest request) {
        assertNotSelfAction(actorUserId, targetUserId, "Cannot change your own account status");

        User actor = loadActiveUser(actorUserId);
        User target = loadActiveUser(targetUserId);
        AccountStatus oldStatus = target.getAccountStatus();
        AccountStatus newStatus = request.accountStatus();

        if (oldStatus != newStatus) {
            target.setAccountStatus(newStatus);
            target = userRepository.save(target);
            if (newStatus != AccountStatus.ACTIVE) {
                refreshTokenRepository.revokeAllActiveByUserId(target.getId(), Instant.now());
            }
            recordAudit(
                    actor,
                    "STATUS_CHANGE",
                    target.getId(),
                    Map.of("accountStatus", oldStatus.name()),
                    Map.of("accountStatus", newStatus.name())
            );
            log.info("Manager userId={} updated status for userId={} from {} to {}",
                    actorUserId, targetUserId, oldStatus, newStatus);
        }

        return toDetailResponse(target);
    }

    @Transactional
    public void softDeleteUser(Long actorUserId, Long targetUserId) {
        assertNotSelfAction(actorUserId, targetUserId, "Cannot delete your own account");

        User actor = loadActiveUser(actorUserId);
        User target = loadActiveUser(targetUserId);
        Instant now = Instant.now();
        AccountStatus oldStatus = target.getAccountStatus();

        target.softDelete(now);
        target.setAccountStatus(AccountStatus.INACTIVE);
        userRepository.save(target);
        refreshTokenRepository.revokeAllActiveByUserId(target.getId(), now);

        recordAudit(
                actor,
                "USER_SOFT_DELETED",
                target.getId(),
                Map.of("accountStatus", oldStatus.name()),
                Map.of("accountStatus", AccountStatus.INACTIVE.name(), "deletedAt", now.toString())
        );
        log.info("Manager userId={} soft-deleted userId={}", actorUserId, targetUserId);
    }

    private User loadActiveUser(Long id) {
        return userRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    private UserDetailResponse toDetailResponse(User user) {
        MemberProfile memberProfile = user.getRole() == UserRole.MEMBER
                ? memberProfileRepository.findByUserId(user.getId()).orElse(null)
                : null;
        CoachProfile coachProfile = user.getRole() == UserRole.COACH
                ? coachProfileRepository.findByUserId(user.getId()).orElse(null)
                : null;
        return UserDetailResponse.from(user, memberProfile, coachProfile);
    }

    private MemberProfile upsertMemberProfile(
            User user,
            MemberProfile existing,
            String fitnessGoal,
            String experienceLevel) {
        MemberProfile profile = existing != null ? existing : new MemberProfile();
        profile.setUser(user);
        if (fitnessGoal != null) {
            profile.setFitnessGoal(fitnessGoal.isBlank() ? null : fitnessGoal.trim());
        }
        if (experienceLevel != null) {
            profile.setExperienceLevel(experienceLevel.isBlank() ? null : experienceLevel.trim());
        }
        return memberProfileRepository.save(profile);
    }

    private CoachProfile upsertCoachProfile(
            User user,
            CoachProfile existing,
            String specialization,
            String bio) {
        CoachProfile profile = existing != null ? existing : new CoachProfile();
        profile.setUser(user);
        if (specialization != null) {
            profile.setSpecialization(specialization.isBlank() ? null : specialization.trim());
        }
        if (bio != null) {
            profile.setBio(bio.isBlank() ? null : bio.trim());
        }
        return coachProfileRepository.save(profile);
    }

    private void recordAudit(
            User actor,
            String action,
            Long entityId,
            Map<String, Object> oldData,
            Map<String, Object> newData) {
        AuditLog logEntry = new AuditLog();
        logEntry.setActor(actor);
        logEntry.setAction(action);
        logEntry.setEntityType("User");
        logEntry.setEntityId(entityId);
        logEntry.setOldData(oldData);
        logEntry.setNewData(newData);
        auditLogRepository.save(logEntry);
    }

    private void assertNotSelfAction(Long actorUserId, Long targetUserId, String message) {
        if (Objects.equals(actorUserId, targetUserId)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, message);
        }
    }
}
