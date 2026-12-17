package fpt.sportcentermanagement.modules.auth.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.OtpPurpose;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.util.EmailUtils;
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
import fpt.sportcentermanagement.modules.user.dto.UserSummaryResponse;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import fpt.sportcentermanagement.security.JwtProperties;
import fpt.sportcentermanagement.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Handles member registration, credential login, refresh token rotation, logout, and password reset.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final EmailService emailService;
    private final boolean logResetToken;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties,
            EmailService emailService,
            @Value("${app.auth.log-reset-token:false}") boolean logResetToken) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.emailService = emailService;
        this.logResetToken = logResetToken;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail = EmailUtils.normalize(request.email());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Email is already registered");
        }

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() != null ? request.phone().trim() : null);
        user.setRole(UserRole.MEMBER);
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setLastLoginAt(Instant.now());

        User saved = userRepository.save(user);
        log.info("Registered new member account userId={}", saved.getId());
        return issueTokenPair(saved);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = EmailUtils.normalize(request.email());
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        assertActiveAccount(user);
        assertEmailVerified(user);
        user.setLastLoginAt(Instant.now());
        User saved = userRepository.save(user);
        log.info("User logged in userId={} role={}", saved.getId(), saved.getRole());
        return issueTokenPair(saved);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public AuthResponse refresh(RefreshTokenRequest request) {
        String tokenHash = jwtService.hashToken(request.refreshToken().trim());
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));

        Instant now = Instant.now();
        if (existing.getRevokedAt() != null) {
            // Revoke all active tokens for this user to contain potential token theft/replay.
            refreshTokenRepository.revokeAllActiveByUserId(existing.getUser().getId(), now);
            log.warn("Refresh token reuse detected for userId={}; revoked active sessions", existing.getUser().getId());
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Refresh token has been revoked");
        }

        if (!existing.getExpiresAt().isAfter(now)) {
            refreshTokenRepository.revokeIfActive(existing.getId(), now);
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Refresh token has expired");
        }

        User user = existing.getUser();
        if (user.isDeleted()) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Account is no longer available");
        }
        assertActiveAccount(user);

        int updated = refreshTokenRepository.revokeIfActive(existing.getId(), now);
        if (updated == 0) {
            refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
            log.warn("Concurrent refresh token reuse detected for userId={}; revoked active sessions", user.getId());
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "Refresh token has been revoked");
        }

        return issueTokenPair(user);
    }

    @Transactional
    public void logout(LogoutRequest request) {
        String tokenHash = jwtService.hashToken(request.refreshToken().trim());
        Optional<RefreshToken> existing = refreshTokenRepository.findByTokenHash(tokenHash);
        existing.ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(Instant.now());
                refreshTokenRepository.save(token);
            }
        });
    }

    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String normalizedEmail = EmailUtils.normalize(request.email());
        userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(user -> !user.isDeleted() && user.getAccountStatus() == AccountStatus.ACTIVE)
                .ifPresent(user -> {
                    Instant now = Instant.now();
                    passwordResetTokenRepository.markAllUnusedAsUsedByUserId(user.getId(), now);

                    String rawToken = jwtService.generateOpaqueToken();
                    PasswordResetToken resetToken = new PasswordResetToken();
                    resetToken.setUser(user);
                    resetToken.setTokenHash(jwtService.hashToken(rawToken));
                    resetToken.setExpiresAt(now.plusMillis(jwtProperties.passwordResetExpirationMs()));
                    passwordResetTokenRepository.save(resetToken);
                    int expireMinutes = Math.max(1, (int) (jwtProperties.passwordResetExpirationMs() / 60_000L));
                    emailService.sendOtpEmail(
                            user.getEmail(),
                            user.getFullName(),
                            rawToken,
                            OtpPurpose.PASSWORD_RESET,
                            expireMinutes
                    );
                    log.info("Issued password reset token for userId={}", user.getId());
                    if (logResetToken) {
                        log.info("[DEV ONLY] Password reset token for userId={}: {}", user.getId(), rawToken);
                    }
                });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = jwtService.hashToken(request.token().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Invalid or expired password reset token"));

        Instant now = Instant.now();
        if (resetToken.getUsedAt() != null || !resetToken.getExpiresAt().isAfter(now)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Invalid or expired password reset token");
        }

        User user = resetToken.getUser();
        if (user.isDeleted() || user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Account cannot reset password in its current state");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);

        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now);
        log.info("Password reset completed for userId={}", user.getId());
    }

    private AuthResponse issueTokenPair(User user) {
        Instant now = Instant.now();
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = jwtService.generateOpaqueToken();

        RefreshToken refreshEntity = new RefreshToken();
        refreshEntity.setUser(user);
        refreshEntity.setTokenHash(jwtService.hashToken(rawRefreshToken));
        refreshEntity.setExpiresAt(now.plusMillis(jwtProperties.refreshExpirationMs()));
        refreshTokenRepository.save(refreshEntity);

        return new AuthResponse(
                accessToken,
                rawRefreshToken,
                "Bearer",
                jwtProperties.accessExpirationMs() / 1000,
                UserSummaryResponse.from(user)
        );
    }

    private void assertActiveAccount(User user) {
        if (user.getAccountStatus() == AccountStatus.LOCKED) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Account is locked");
        }
        if (user.getAccountStatus() == AccountStatus.INACTIVE) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "Account is inactive");
        }
    }

    private void assertEmailVerified(User user) {
        if (!user.isEmailVerified()) {
            throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "Email is not verified. Please verify your email with OTP before logging in"
            );
        }
    }
}
