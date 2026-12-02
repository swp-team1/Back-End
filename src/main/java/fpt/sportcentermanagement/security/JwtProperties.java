package fpt.sportcentermanagement.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Externalized JWT and token lifetime settings bound from {@code app.jwt.*}.
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        String secret,
        long accessExpirationMs,
        long refreshExpirationMs,
        long passwordResetExpirationMs
) {
}
