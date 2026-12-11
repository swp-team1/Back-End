package fpt.sportcentermanagement.modules.auth.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.OtpPurpose;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.util.EmailUtils;
import fpt.sportcentermanagement.modules.auth.dto.SendOtpRequest;
import fpt.sportcentermanagement.modules.auth.dto.VerifyOtpRequest;
import fpt.sportcentermanagement.modules.auth.dto.VerifyOtpResponse;
import fpt.sportcentermanagement.modules.auth.entity.EmailOtpToken;
import fpt.sportcentermanagement.modules.auth.mail.EmailService;
import fpt.sportcentermanagement.modules.auth.repository.EmailOtpTokenRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import fpt.sportcentermanagement.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

/**
 * Generates, sends, and verifies hashed 6-digit email OTP codes with attempt limiting.
 */
@Service
public class EmailOtpService {

    private static final Logger log = LoggerFactory.getLogger(EmailOtpService.class);

    private final EmailOtpTokenRepository otpTokenRepository;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final EmailService emailService;
    private final int expirationMinutes;
    private final int maxAttempts;
    private final boolean logOtpInDev;
    private final long resendCooldownSeconds;
    private final SecureRandom secureRandom = new SecureRandom();

    public EmailOtpService(
            EmailOtpTokenRepository otpTokenRepository,
            UserRepository userRepository,
            JwtService jwtService,
            EmailService emailService,
            @Value("${app.auth.otp.expiration-minutes:5}") int expirationMinutes,
            @Value("${app.auth.otp.max-attempts:5}") int maxAttempts,
            @Value("${app.auth.log-reset-token:false}") boolean logOtpInDev) {
        this(otpTokenRepository, userRepository, jwtService, emailService, expirationMinutes,
                maxAttempts, logOtpInDev, 60L);
    }

    @Autowired
    public EmailOtpService(
            EmailOtpTokenRepository otpTokenRepository,
            UserRepository userRepository,
            JwtService jwtService,
            EmailService emailService,
            @Value("${app.auth.otp.expiration-minutes:5}") int expirationMinutes,
            @Value("${app.auth.otp.max-attempts:5}") int maxAttempts,
            @Value("${app.auth.log-reset-token:false}") boolean logOtpInDev,
            @Value("${app.auth.otp.resend-cooldown-seconds:60}") long resendCooldownSeconds) {
        this.otpTokenRepository = otpTokenRepository;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.emailService = emailService;
        this.expirationMinutes = expirationMinutes > 0 ? expirationMinutes : 5;
        this.maxAttempts = maxAttempts > 0 ? maxAttempts : 5;
        this.logOtpInDev = logOtpInDev;
        this.resendCooldownSeconds = Math.max(1L, resendCooldownSeconds);
    }

    @Transactional
    public void sendOtp(SendOtpRequest request) {
        String normalizedEmail = EmailUtils.normalize(request.email());
        OtpPurpose purpose = request.purpose() != null ? request.purpose() : OtpPurpose.EMAIL_VERIFICATION;

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(u -> !u.isDeleted() && u.getAccountStatus() == AccountStatus.ACTIVE)
                .orElse(null);

        if (user == null) {
            // Do not leak account existence
            return;
        }

        // Serialize sends per account, then enforce a silent cooldown so the public endpoint
        // cannot be used to repeatedly send mail or to reveal whether an address is registered.
        user = userRepository.findByIdForUpdateAndDeletedAtIsNull(user.getId()).orElse(null);
        Instant now = Instant.now();
        if (user == null || user.getAccountStatus() != AccountStatus.ACTIVE
                || otpTokenRepository.existsByEmailIgnoreCaseAndPurposeAndCreatedAtGreaterThanEqual(
                normalizedEmail, purpose, now.minusSeconds(resendCooldownSeconds))
                || otpTokenRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtGreaterThanEqual(
                normalizedEmail, purpose, now.minus(Duration.ofHours(1))) >= 5) {
            return;
        }

        otpTokenRepository.invalidateAllUnused(normalizedEmail, purpose, now);

        String otpCode = generateSixDigitOtp();
        EmailOtpToken entity = new EmailOtpToken();
        entity.setUser(user);
        entity.setEmail(normalizedEmail);
        entity.setPurpose(purpose);
        entity.setCodeHash(jwtService.hashToken(otpCode));
        entity.setExpiresAt(now.plus(Duration.ofMinutes(expirationMinutes)));
        otpTokenRepository.save(entity);

        emailService.sendOtpEmail(normalizedEmail, user.getFullName(), otpCode, purpose, expirationMinutes);
        if (logOtpInDev) {
            log.info("[DEV ONLY] Email OTP ({}) for userId={}: {}", purpose, user.getId(), otpCode);
        }
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public VerifyOtpResponse verifyOtp(VerifyOtpRequest request) {
        String normalizedEmail = EmailUtils.normalize(request.email());
        OtpPurpose purpose = request.purpose() != null ? request.purpose() : OtpPurpose.EMAIL_VERIFICATION;

        EmailOtpToken token = otpTokenRepository
                .findTopByEmailIgnoreCaseAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(normalizedEmail, purpose)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Invalid or expired OTP code"));

        Instant now = Instant.now();
        if (!token.getExpiresAt().isAfter(now)) {
            token.setUsedAt(now);
            otpTokenRepository.save(token);
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Invalid or expired OTP code");
        }

        if (token.getAttempts() >= maxAttempts) {
            token.setUsedAt(now);
            otpTokenRepository.save(token);
            throw new BusinessException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Maximum OTP attempts exceeded; please request a new code"
            );
        }

        String providedHash = jwtService.hashToken(request.otp().trim());
        boolean matches = MessageDigest.isEqual(
                token.getCodeHash().getBytes(StandardCharsets.UTF_8),
                providedHash.getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            token.setAttempts(token.getAttempts() + 1);
            if (token.getAttempts() >= maxAttempts) {
                token.setUsedAt(now);
            }
            otpTokenRepository.save(token);
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Invalid or expired OTP code");
        }

        token.setUsedAt(now);
        otpTokenRepository.save(token);

        if (purpose == OtpPurpose.EMAIL_VERIFICATION && token.getUser() != null) {
            User user = token.getUser();
            user.setEmailVerifiedAt(now);
            userRepository.save(user);
        }

        return new VerifyOtpResponse(normalizedEmail, purpose, true, now);
    }

    public String generateSixDigitOtp() {
        return String.format("%06d", secureRandom.nextInt(1_000_000));
    }
}
