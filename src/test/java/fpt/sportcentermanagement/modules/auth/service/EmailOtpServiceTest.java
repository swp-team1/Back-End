package fpt.sportcentermanagement.modules.auth.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.OtpPurpose;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.auth.dto.SendOtpRequest;
import fpt.sportcentermanagement.modules.auth.dto.VerifyOtpRequest;
import fpt.sportcentermanagement.modules.auth.dto.VerifyOtpResponse;
import fpt.sportcentermanagement.modules.auth.entity.EmailOtpToken;
import fpt.sportcentermanagement.modules.auth.mail.EmailService;
import fpt.sportcentermanagement.modules.auth.repository.EmailOtpTokenRepository;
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

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailOtpServiceTest {

    @Mock private EmailOtpTokenRepository otpTokenRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailService emailService;

    private JwtService jwtService;
    private EmailOtpService emailOtpService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(new JwtProperties(
                "unit-test-jwt-secret-must-be-at-least-32-characters!",
                900_000L,
                604_800_000L,
                900_000L
        ));
        emailOtpService = new EmailOtpService(
                otpTokenRepository,
                userRepository,
                jwtService,
                emailService,
                5,
                3,
                false
        );
    }

    @Test
    void sendOtpInvalidatesPreviousStoresHashAndSendsEmail() {
        User user = activeMember(10L, "member@example.com");
        when(userRepository.findByEmailIgnoreCase("member@example.com")).thenReturn(Optional.of(user));
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(10L)).thenReturn(Optional.of(user));
        when(otpTokenRepository.existsByEmailIgnoreCaseAndPurposeAndCreatedAtGreaterThanEqual(
                eq("member@example.com"), eq(OtpPurpose.EMAIL_VERIFICATION), any(Instant.class)
        )).thenReturn(false);
        when(otpTokenRepository.countByEmailIgnoreCaseAndPurposeAndCreatedAtGreaterThanEqual(
                eq("member@example.com"), eq(OtpPurpose.EMAIL_VERIFICATION), any(Instant.class)
        )).thenReturn(0L);
        when(otpTokenRepository.save(any(EmailOtpToken.class))).thenAnswer(inv -> inv.getArgument(0));

        emailOtpService.sendOtp(new SendOtpRequest(" MEMBER@Example.com ", OtpPurpose.EMAIL_VERIFICATION));

        verify(otpTokenRepository).invalidateAllUnused(
                eq("member@example.com"), eq(OtpPurpose.EMAIL_VERIFICATION), any(Instant.class)
        );

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendOtpEmail(
                eq("member@example.com"),
                eq("Member User"),
                codeCaptor.capture(),
                eq(OtpPurpose.EMAIL_VERIFICATION),
                eq(5)
        );
        String sentCode = codeCaptor.getValue();
        assertThat(sentCode).matches("^\\d{6}$");

        ArgumentCaptor<EmailOtpToken> savedCaptor = ArgumentCaptor.forClass(EmailOtpToken.class);
        verify(otpTokenRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getCodeHash()).isEqualTo(jwtService.hashToken(sentCode));
        assertThat(savedCaptor.getValue().getCodeHash()).isNotEqualTo(sentCode);
    }

    @Test
    void sendOtpSilentlyIgnoresUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("missing@example.com")).thenReturn(Optional.empty());

        emailOtpService.sendOtp(new SendOtpRequest("missing@example.com", OtpPurpose.EMAIL_VERIFICATION));

        verifyNoInteractions(otpTokenRepository, emailService);
    }

    @Test
    void sendOtpSilentlyEnforcesResendCooldown() {
        User user = activeMember(13L, "member@example.com");
        when(userRepository.findByEmailIgnoreCase("member@example.com")).thenReturn(Optional.of(user));
        when(userRepository.findByIdForUpdateAndDeletedAtIsNull(13L)).thenReturn(Optional.of(user));
        when(otpTokenRepository.existsByEmailIgnoreCaseAndPurposeAndCreatedAtGreaterThanEqual(
                eq("member@example.com"), eq(OtpPurpose.EMAIL_VERIFICATION), any(Instant.class)
        )).thenReturn(true);

        emailOtpService.sendOtp(new SendOtpRequest("member@example.com", OtpPurpose.EMAIL_VERIFICATION));

        verifyNoInteractions(emailService);
        verify(otpTokenRepository, never()).save(any(EmailOtpToken.class));
        verify(otpTokenRepository, never()).invalidateAllUnused(any(), any(), any());
    }

    @Test
    void verifyOtpMarksTokenUsedAndSetsEmailVerifiedAt() {
        User user = activeMember(11L, "verify@example.com");
        EmailOtpToken token = new EmailOtpToken();
        token.setUser(user);
        token.setEmail("verify@example.com");
        token.setPurpose(OtpPurpose.EMAIL_VERIFICATION);
        token.setCodeHash(jwtService.hashToken("654321"));
        token.setExpiresAt(Instant.now().plusSeconds(300));

        when(otpTokenRepository.findTopByEmailIgnoreCaseAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(
                "verify@example.com", OtpPurpose.EMAIL_VERIFICATION
        )).thenReturn(Optional.of(token));

        VerifyOtpResponse response = emailOtpService.verifyOtp(
                new VerifyOtpRequest("VERIFY@Example.com", OtpPurpose.EMAIL_VERIFICATION, "654321")
        );

        assertThat(response.verified()).isTrue();
        assertThat(response.email()).isEqualTo("verify@example.com");
        assertThat(token.getUsedAt()).isNotNull();
        assertThat(user.isEmailVerified()).isTrue();
        verify(userRepository).save(user);
    }

    @Test
    void verifyOtpIncrementsAttemptsAndRejectsWhenMaxAttemptsReached() {
        User user = activeMember(12L, "lock@example.com");
        EmailOtpToken token = new EmailOtpToken();
        token.setUser(user);
        token.setEmail("lock@example.com");
        token.setPurpose(OtpPurpose.EMAIL_VERIFICATION);
        token.setCodeHash(jwtService.hashToken("111111"));
        token.setExpiresAt(Instant.now().plusSeconds(300));
        token.setAttempts(2);

        when(otpTokenRepository.findTopByEmailIgnoreCaseAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(
                "lock@example.com", OtpPurpose.EMAIL_VERIFICATION
        )).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> emailOtpService.verifyOtp(
                new VerifyOtpRequest("lock@example.com", OtpPurpose.EMAIL_VERIFICATION, "999999")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(token.getAttempts()).isEqualTo(3);
        assertThat(token.getUsedAt()).isNotNull();

        // If a token already has attempts >= maxAttempts, returns 429 TOO_MANY_REQUESTS
        token.setUsedAt(null);
        assertThatThrownBy(() -> emailOtpService.verifyOtp(
                new VerifyOtpRequest("lock@example.com", OtpPurpose.EMAIL_VERIFICATION, "111111")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void verifyOtpRejectsExpiredCode() {
        EmailOtpToken token = new EmailOtpToken();
        token.setEmail("expired@example.com");
        token.setPurpose(OtpPurpose.EMAIL_VERIFICATION);
        token.setCodeHash(jwtService.hashToken("123456"));
        token.setExpiresAt(Instant.now().minusSeconds(10));

        when(otpTokenRepository.findTopByEmailIgnoreCaseAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(
                "expired@example.com", OtpPurpose.EMAIL_VERIFICATION
        )).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> emailOtpService.verifyOtp(
                new VerifyOtpRequest("expired@example.com", OtpPurpose.EMAIL_VERIFICATION, "123456")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(token.getUsedAt()).isNotNull();
    }

    private User activeMember(Long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setPassword("encoded");
        user.setFullName("Member User");
        user.setRole(UserRole.MEMBER);
        user.setAccountStatus(AccountStatus.ACTIVE);
        return user;
    }
}
