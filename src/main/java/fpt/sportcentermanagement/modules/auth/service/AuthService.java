package fpt.sportcentermanagement.modules.auth.service;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.auth.dto.AuthTokenResponse;
import fpt.sportcentermanagement.modules.auth.dto.LoginRequest;
import fpt.sportcentermanagement.modules.auth.entity.RefreshToken;
import fpt.sportcentermanagement.modules.auth.repository.RefreshTokenRepository;
import fpt.sportcentermanagement.modules.user.dto.RegisterMemberRequest;
import fpt.sportcentermanagement.modules.user.dto.UserResponse;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import fpt.sportcentermanagement.modules.user.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

@Service
public class AuthService {

    private static final String TOKEN_ISSUER = "sports-center-management";

    private final UserService userService;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final Clock clock;
    private final Duration accessTokenTtl;
    private final Duration refreshTokenTtl;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserService userService,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtEncoder jwtEncoder,
            Clock clock,
            @Value("${app.jwt.access-token-ttl:PT15M}") Duration accessTokenTtl,
            @Value("${app.jwt.refresh-token-ttl:P30D}") Duration refreshTokenTtl) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.accessTokenTtl = accessTokenTtl;
        this.refreshTokenTtl = refreshTokenTtl;
        if (accessTokenTtl.isZero() || accessTokenTtl.isNegative()
                || refreshTokenTtl.isZero() || refreshTokenTtl.isNegative()) {
            throw new IllegalArgumentException("JWT token lifetimes must be positive");
        }
    }

    @Transactional
    public UserResponse registerMember(RegisterMemberRequest request) {
        return userService.registerMember(request);
    }

    @Transactional
    public AuthTokenResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> invalidCredentials());

        if (!passwordEncoder.matches(request.password(), user.getPassword())
                || user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw invalidCredentials();
        }

        user.setLastLoginAt(clock.instant());
        return issueTokens(user);
    }

    @Transactional(noRollbackFor = BusinessException.class)
    public AuthTokenResponse refresh(String rawRefreshToken) {
        Instant now = clock.instant();
        RefreshToken storedToken = refreshTokenRepository
                .findByTokenHashForUpdate(hashToken(rawRefreshToken))
                .orElseThrow(this::invalidRefreshToken);

        if (storedToken.getRevokedAt() != null || !storedToken.getExpiresAt().isAfter(now)) {
            throw invalidRefreshToken();
        }

        User user = storedToken.getUser();
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            storedToken.setRevokedAt(now);
            throw invalidRefreshToken();
        }

        storedToken.setRevokedAt(now);
        return issueTokens(user);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokenRepository.findByTokenHashForUpdate(hashToken(rawRefreshToken))
                .filter(token -> token.getRevokedAt() == null)
                .ifPresent(token -> token.setRevokedAt(clock.instant()));
    }

    private AuthTokenResponse issueTokens(User user) {
        Instant now = clock.instant();
        Instant accessExpiresAt = now.plus(accessTokenTtl);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(TOKEN_ISSUER)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(accessExpiresAt)
                .claim("roles", List.of("ROLE_" + user.getRole().name()))
                .build();

        String accessToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims
        )).getTokenValue();

        String rawRefreshToken = generateRefreshToken();
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTokenHash(hashToken(rawRefreshToken));
        refreshToken.setExpiresAt(now.plus(refreshTokenTtl));
        refreshTokenRepository.save(refreshToken);

        return new AuthTokenResponse(
                accessToken,
                "Bearer",
                accessTokenTtl.toSeconds(),
                rawRefreshToken
        );
    }

    private String generateRefreshToken() {
        byte[] bytes = new byte[64];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private BusinessException invalidCredentials() {
        return new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }

    private BusinessException invalidRefreshToken() {
        return new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid or expired refresh token");
    }
}
