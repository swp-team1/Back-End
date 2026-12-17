package fpt.sportcentermanagement.modules.auth.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.OtpPurpose;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.auth.dto.AuthResponse;
import fpt.sportcentermanagement.modules.auth.dto.ForgotPasswordRequest;
import fpt.sportcentermanagement.modules.auth.dto.LoginRequest;
import fpt.sportcentermanagement.modules.auth.dto.LogoutRequest;
import fpt.sportcentermanagement.modules.auth.dto.RefreshTokenRequest;
import fpt.sportcentermanagement.modules.auth.dto.RegisterRequest;
import fpt.sportcentermanagement.modules.auth.dto.ResetPasswordRequest;
import fpt.sportcentermanagement.modules.auth.entity.PasswordResetToken;
import fpt.sportcentermanagement.modules.auth.entity.RefreshToken;
import fpt.sportcentermanagement.modules.auth.mail.EmailService;
import fpt.sportcentermanagement.modules.auth.repository.PasswordResetTokenRepository;
import fpt.sportcentermanagement.modules.auth.repository.RefreshTokenRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import fpt.sportcentermanagement.security.JwtProperties;
import fpt.sportcentermanagement.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private EmailService emailService;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        JwtProperties properties = new JwtProperties(
                "unit-test-jwt-secret-must-be-at-least-32-characters!",
                900_000L,
                604_800_000L,
                900_000L
        );
        jwtService = new JwtService(properties);
        authService = new AuthService(
                userRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                passwordEncoder,
                jwtService,
                properties,
                emailService,
                false
        );
    }

    @Test
    void registerNormalizesEmailForcesMemberRoleAndHashesRefreshToken() {
        RegisterRequest request = new RegisterRequest("  Member.One@Example.COM ", "Secret@123", "Member One", "0901234567");
        when(userRepository.existsByEmailIgnoreCase("member.one@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(10L);
            return u;
        });
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse response = authService.register(request);

        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.user().email()).isEqualTo("member.one@example.com");
        assertThat(response.user().role()).isEqualTo(UserRole.MEMBER);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(passwordEncoder.matches("Secret@123", userCaptor.getValue().getPassword())).isTrue();
        assertThat(userCaptor.getValue().getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);

        ArgumentCaptor<RefreshToken> tokenCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(tokenCaptor.capture());
        assertThat(tokenCaptor.getValue().getTokenHash()).isEqualTo(jwtService.hashToken(response.refreshToken()));
        assertThat(tokenCaptor.getValue().getTokenHash()).isNotEqualTo(response.refreshToken());
    }

    @Test
    void registerRejectsDuplicateEmailWithConflict() {
        when(userRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest(" DUP@Example.com ", "Secret@123", "Dup User", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void loginUpdatesLastLoginAndRejectsLockedInactiveOrBadPassword() {
        User activeUser = activeMember(1L, "user@example.com", passwordEncoder.encode("Secret@123"));
        when(userRepository.findByEmailIgnoreCase("user@example.com")).thenReturn(Optional.of(activeUser));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse response = authService.login(new LoginRequest(" USER@Example.com ", "Secret@123"));
        assertThat(response.accessToken()).isNotBlank();
        assertThat(activeUser.getLastLoginAt()).isNotNull();

        assertThatThrownBy(() -> authService.login(new LoginRequest("user@example.com", "WrongPass123")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        activeUser.setAccountStatus(AccountStatus.LOCKED);
        assertThatThrownBy(() -> authService.login(new LoginRequest("user@example.com", "Secret@123")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

        activeUser.setAccountStatus(AccountStatus.ACTIVE);
        activeUser.setEmailVerifiedAt(null);
        assertThatThrownBy(() -> authService.login(new LoginRequest("user@example.com", "Secret@123")))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> {
                    BusinessException be = (BusinessException) e;
                    assertThat(be.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(be.getMessage()).contains("not verified");
                });

        activeUser.setEmailVerifiedAt(Instant.now());
        activeUser.softDelete(Instant.now());
        assertThatThrownBy(() -> authService.login(new LoginRequest("user@example.com", "Secret@123")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void refreshRotatesTokenAndRevokesAllOnReuseAttempt() {
        User user = activeMember(2L, "refresh@example.com", "hash");
        String rawRefresh = "raw-refresh-token-1";
        RefreshToken existing = new RefreshToken();
        existing.setId(100L);
        existing.setUser(user);
        existing.setTokenHash(jwtService.hashToken(rawRefresh));
        existing.setExpiresAt(Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(jwtService.hashToken(rawRefresh)))
                .thenReturn(Optional.of(existing));
        when(refreshTokenRepository.revokeIfActive(eq(100L), any(Instant.class)))
                .thenReturn(1)
                .thenReturn(0);
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse rotated = authService.refresh(new RefreshTokenRequest(rawRefresh));
        assertThat(rotated.refreshToken()).isNotEqualTo(rawRefresh);

        // Concurrent reuse (revokeIfActive returns 0) triggers family revocation
        assertThatThrownBy(() -> authService.refresh(new RefreshTokenRequest(rawRefresh)))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(2L), any(Instant.class));
    }

    @Test
    void logoutRevokesActiveRefreshToken() {
        User user = activeMember(3L, "logout@example.com", "hash");
        String rawRefresh = "raw-logout-token";
        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setTokenHash(jwtService.hashToken(rawRefresh));
        token.setExpiresAt(Instant.now().plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHash(jwtService.hashToken(rawRefresh)))
                .thenReturn(Optional.of(token));

        authService.logout(new LogoutRequest(rawRefresh));
        assertThat(token.getRevokedAt()).isNotNull();
        verify(refreshTokenRepository).save(token);
    }

    @Test
    void forgotAndResetPasswordUpdatesHashConsumesTokenAndRevokesSessions() {
        User user = activeMember(4L, "reset@example.com", passwordEncoder.encode("OldPass@123"));
        when(userRepository.findByEmailIgnoreCase("reset@example.com")).thenReturn(Optional.of(user));
        when(passwordResetTokenRepository.save(any(PasswordResetToken.class))).thenAnswer(inv -> inv.getArgument(0));

        authService.forgotPassword(new ForgotPasswordRequest(" RESET@Example.com "));
        verify(passwordResetTokenRepository).markAllUnusedAsUsedByUserId(eq(4L), any(Instant.class));
        verify(passwordResetTokenRepository).save(any(PasswordResetToken.class));
        verify(emailService).sendOtpEmail(
                eq("reset@example.com"),
                eq("Test User"),
                any(String.class),
                eq(OtpPurpose.PASSWORD_RESET),
                eq(15)
        );

        String rawReset = "raw-reset-token";
        PasswordResetToken resetEntity = new PasswordResetToken();
        resetEntity.setUser(user);
        resetEntity.setTokenHash(jwtService.hashToken(rawReset));
        resetEntity.setExpiresAt(Instant.now().plusSeconds(600));

        when(passwordResetTokenRepository.findByTokenHash(jwtService.hashToken(rawReset)))
                .thenReturn(Optional.of(resetEntity));

        authService.resetPassword(new ResetPasswordRequest(rawReset, "NewPass@123"));

        assertThat(passwordEncoder.matches("NewPass@123", user.getPassword())).isTrue();
        assertThat(resetEntity.getUsedAt()).isNotNull();
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(4L), any(Instant.class));
    }

    private User activeMember(Long id, String email, String encodedPassword) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setPassword(encodedPassword);
        user.setFullName("Test User");
        user.setRole(UserRole.MEMBER);
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setEmailVerifiedAt(Instant.now());
        return user;
    }
}
