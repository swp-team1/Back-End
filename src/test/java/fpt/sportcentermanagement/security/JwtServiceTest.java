package fpt.sportcentermanagement.security;

import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.user.entity.User;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String VALID_SECRET = "super-secret-jwt-key-for-unit-tests-at-least-32-bytes";

    @Test
    void rejectsMissingOrShortJwtSecret() {
        JwtProperties emptyProps = new JwtProperties("", 900_000L, 604_800_000L, 900_000L);
        assertThatThrownBy(() -> new JwtService(emptyProps))
                .isInstanceOf(IllegalStateException.class);

        JwtProperties shortProps = new JwtProperties("too-short", 900_000L, 604_800_000L, 900_000L);
        assertThatThrownBy(() -> new JwtService(shortProps))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void generatesAndValidatesAccessTokenClaims() {
        JwtService jwtService = new JwtService(new JwtProperties(VALID_SECRET, 900_000L, 604_800_000L, 900_000L));
        User user = new User();
        user.setId(42L);
        user.setEmail("member@sportscenter.local");
        user.setRole(UserRole.MEMBER);

        String token = jwtService.generateAccessToken(user);

        assertThat(jwtService.isTokenValid(token)).isTrue();
        Claims claims = jwtService.parseClaims(token);
        assertThat(claims.getSubject()).isEqualTo("member@sportscenter.local");
        assertThat(claims.get("uid", Long.class)).isEqualTo(42L);
        assertThat(claims.get("role", String.class)).isEqualTo("MEMBER");
        assertThat(claims.getExpiration().toInstant()).isAfter(Instant.now());
    }

    @Test
    void rejectsTamperedOrExpiredToken() {
        JwtService jwtService = new JwtService(new JwtProperties(VALID_SECRET, 900_000L, 604_800_000L, 900_000L));
        User user = new User();
        user.setId(7L);
        user.setEmail("coach@sportscenter.local");
        user.setRole(UserRole.COACH);

        String validToken = jwtService.generateAccessToken(user);
        String[] parts = validToken.split("\\.");
        String tamperedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"hacker@evil.com\"}".getBytes(StandardCharsets.UTF_8));
        String tamperedToken = parts[0] + "." + tamperedPayload + "." + parts[2];

        assertThat(jwtService.isTokenValid(tamperedToken)).isFalse();

        JwtService expiredJwtService = new JwtService(new JwtProperties(VALID_SECRET, -1000L, 604_800_000L, 900_000L));
        String expiredToken = expiredJwtService.generateAccessToken(user);
        assertThat(jwtService.isTokenValid(expiredToken)).isFalse();
    }

    @Test
    void hashesOpaqueTokensDeterministicallyWithSha256() {
        JwtService jwtService = new JwtService(new JwtProperties(VALID_SECRET, 900_000L, 604_800_000L, 900_000L));

        String raw1 = jwtService.generateOpaqueToken();
        String raw2 = jwtService.generateOpaqueToken();

        assertThat(raw1).isNotBlank().isNotEqualTo(raw2);
        String hash1 = jwtService.hashToken(raw1);
        assertThat(hash1).hasSize(64).matches("^[0-9a-f]{64}$");
        assertThat(jwtService.hashToken(raw1)).isEqualTo(hash1);
        assertThat(jwtService.hashToken(raw2)).isNotEqualTo(hash1);
    }
}
