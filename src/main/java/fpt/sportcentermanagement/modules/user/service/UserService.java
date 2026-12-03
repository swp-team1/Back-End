package fpt.sportcentermanagement.modules.user.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.auth.repository.RefreshTokenRepository;
import fpt.sportcentermanagement.modules.user.dto.CreateManagedUserRequest;
import fpt.sportcentermanagement.modules.user.dto.RegisterMemberRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateAccountStatusRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateMyProfileRequest;
import fpt.sportcentermanagement.modules.user.dto.UserResponse;
import fpt.sportcentermanagement.modules.user.entity.CoachProfile;
import fpt.sportcentermanagement.modules.user.entity.MemberProfile;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.CoachProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final CoachProfileRepository coachProfileRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public UserService(
            UserRepository userRepository,
            MemberProfileRepository memberProfileRepository,
            CoachProfileRepository coachProfileRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            Clock clock) {
        this.userRepository = userRepository;
        this.memberProfileRepository = memberProfileRepository;
        this.coachProfileRepository = coachProfileRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional
    public UserResponse registerMember(RegisterMemberRequest request) {
        User user = createUser(
                request.email(),
                request.password(),
                request.fullName(),
                request.phone(),
                UserRole.MEMBER
        );

        MemberProfile profile = new MemberProfile();
        profile.setUser(user);
        memberProfileRepository.save(profile);
        return toResponse(user);
    }

    @Transactional
    public UserResponse createManagedUser(CreateManagedUserRequest request) {
        User user = createUser(
                request.email(),
                request.password(),
                request.fullName(),
                request.phone(),
                request.role()
        );

        if (user.getRole() == UserRole.MEMBER) {
            MemberProfile profile = new MemberProfile();
            profile.setUser(user);
            profile.setFitnessGoal(request.fitnessGoal());
            profile.setExperienceLevel(request.experienceLevel());
            memberProfileRepository.save(profile);
        } else if (user.getRole() == UserRole.COACH) {
            CoachProfile profile = new CoachProfile();
            profile.setUser(user);
            profile.setSpecialization(request.specialization());
            profile.setBio(request.bio());
            coachProfileRepository.save(profile);
        }

        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getUser(Long userId) {
        return toResponse(findUser(userId));
    }

    @Transactional(readOnly = true)
    public UserResponse getMember(Long memberId) {
        User user = findUser(memberId);
        if (user.getRole() != UserRole.MEMBER) {
            throw new ResourceNotFoundException("Member", memberId);
        }
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> searchUsers(String searchTerm, UserRole role, Pageable pageable) {
        return userRepository.search(normalizeSearchTerm(searchTerm), role, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> searchMembers(String searchTerm, Pageable pageable) {
        return searchUsers(searchTerm, UserRole.MEMBER, pageable);
    }

    @Transactional
    public UserResponse updateMyProfile(Long userId, UpdateMyProfileRequest request) {
        User user = findUser(userId);
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone());
        return toResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse updateAccountStatus(Long userId, UpdateAccountStatusRequest request) {
        User user = findUser(userId);
        user.setAccountStatus(request.accountStatus());
        if (request.accountStatus() != AccountStatus.ACTIVE) {
            refreshTokenRepository.revokeAllActiveForUser(userId, clock.instant());
        }
        return toResponse(userRepository.save(user));
    }

    private User createUser(String email, String rawPassword, String fullName, String phone, UserRole role) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Password must not exceed 72 UTF-8 bytes");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Email is already registered");
        }

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setFullName(fullName.trim());
        user.setPhone(phone);
        user.setRole(role);
        user.setAccountStatus(AccountStatus.ACTIVE);
        return userRepository.save(user);
    }

    private User findUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    private String normalizeSearchTerm(String searchTerm) {
        if (searchTerm == null || searchTerm.isBlank()) {
            return null;
        }
        return searchTerm.trim();
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getRole(),
                user.getAccountStatus()
        );
    }
}
