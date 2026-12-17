package fpt.sportcentermanagement.api;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?"
)
class AuthApiPostgresTest extends PostgresApiTestSupport {

    @Test
    void registrationAndLoginPersistMemberAndProtectMemberApi() throws Exception {
        String email = uniqueEmail("auth");

        String memberId = registerMember(email);
        exchange(
                HttpMethod.POST,
                "/api/v1/auth/login",
                null,
                java.util.Map.of("email", email, "password", PASSWORD),
                403
        );
        verifyUserEmail(email);
        String accessToken = login(email, PASSWORD);

        assertThat(memberId).isNotBlank();
        assertThat(accessToken).isNotBlank();
        assertThat(userRepository.findByEmailIgnoreCase(email)).isPresent();

        exchange(HttpMethod.GET, "/api/v1/bookings/me", accessToken, null, 200);
        exchange(HttpMethod.GET, "/api/v1/bookings/me", null, null, 401);
    }

    @Test
    void invalidCredentialsAreRejected() throws Exception {
        String email = uniqueEmail("invalid-auth");
        registerMember(email);

        exchange(
                HttpMethod.POST,
                "/api/v1/auth/login",
                null,
                java.util.Map.of("email", email, "password", "wrong-password"),
                401
        );
    }
}
