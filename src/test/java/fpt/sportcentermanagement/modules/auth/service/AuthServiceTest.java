package fpt.sportcentermanagement.modules.auth.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.auth.dto.AuthTokenResponse;
import fpt.sportcentermanagement.modules.auth.dto.LoginRequest;
import fpt.sportcentermanagement.modules.auth.entity.RefreshToken;
import fpt.sportcentermanagement.modules.auth.repository.RefreshTokenRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import fpt.sportcentermanagement.modules.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-02T00:00:00Z");

    @Mock
    private UserService userService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtEncoder jwtEncoder;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userService,
                userRepository,
                refreshTokenRepository,
                passwordEncoder,
                jwtEncoder,
                Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofMinutes(15),
                Duration.ofDays(30)
        );
    }

    @Test
    void loginIssuesAccessAndOpaqueRefreshTokens() {
        User user = new User();
        user.setId(9L);
        user.setEmail("member@example.com");
        user.setPassword("stored-password-hash");
        user.setRole(UserRole.MEMBER);
        user.setAccountStatus(AccountStatus.ACTIVE);

        Jwt encodedJwt = Jwt.withTokenValue("signed-access-token")
                .header("alg", "HS256")
                .subject("9")
                .issuedAt(NOW)
                .expiresAt(NOW.plusSeconds(900))
                .build();
        when(userRepository.findByEmailIgnoreCase("member@example.com")).thenReturn(java.util.Optional.of(user));
        when(passwordEncoder.matches("password", "stored-password-hash")).thenReturn(true);
        when(jwtEncoder.encode(any(JwtEncoderParameters.class))).thenReturn(encodedJwt);

        AuthTokenResponse response = authService.login(new LoginRequest("Member@Example.com", "password"));

        assertEquals("signed-access-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(900, response.expiresIn());
        assertFalse(response.refreshToken().isBlank());

        ArgumentCaptor<RefreshToken> tokenCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(tokenCaptor.capture());
        assertNotEquals(response.refreshToken(), tokenCaptor.getValue().getTokenHash());
        assertEquals(NOW.plus(Duration.ofDays(30)), tokenCaptor.getValue().getExpiresAt());
        assertEquals(NOW, user.getLastLoginAt());
    }

    @Test
    void loginRejectsIncorrectPasswordWithoutIssuingRefreshToken() {
        User user = new User();
        user.setEmail("member@example.com");
        user.setPassword("stored-password-hash");
        user.setAccountStatus(AccountStatus.ACTIVE);
        when(userRepository.findByEmailIgnoreCase("member@example.com")).thenReturn(java.util.Optional.of(user));
        when(passwordEncoder.matches("wrong", "stored-password-hash")).thenReturn(false);

        assertThrows(
                BusinessException.class,
                () -> authService.login(new LoginRequest("member@example.com", "wrong"))
        );

        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }
}
