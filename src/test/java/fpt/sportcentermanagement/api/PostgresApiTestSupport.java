package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

abstract class PostgresApiTestSupport {

    protected static final String PASSWORD = "Harness-Password-123";
    private static final String TEST_DATABASE_URL_PATTERN =
            "^jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?$";

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${spring.datasource.url}")
    private String databaseUrl;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected MembershipPackageRepository membershipPackageRepository;

    @LocalServerPort
    private int port;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @BeforeEach
    void clearDedicatedTestDatabaseBeforeTest() {
        clearDedicatedTestDatabase();
    }

    @AfterEach
    void clearDedicatedTestDatabaseAfterTest() {
        clearDedicatedTestDatabase();
    }

    protected JsonNode exchange(
            HttpMethod method,
            String path,
            String accessToken,
            Object body,
            int expectedStatus) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
        if (body != null) {
            request.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
            request.method(method.name(), HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        } else {
            request.method(method.name(), HttpRequest.BodyPublishers.noBody());
        }
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }

        HttpResponse<String> response = httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        return objectMapper.readTree(response.body());
    }

    protected JsonNode exchangeWithAuthHeader(
            HttpMethod method,
            String path,
            String authorizationHeader,
            Object body,
            int expectedStatus) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
        if (body != null) {
            request.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
            request.method(method.name(), HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)));
        } else {
            request.method(method.name(), HttpRequest.BodyPublishers.noBody());
        }
        if (authorizationHeader != null) {
            request.header(HttpHeaders.AUTHORIZATION, authorizationHeader);
        }

        HttpResponse<String> response = httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        return objectMapper.readTree(response.body());
    }

    protected byte[] exchangeBytes(String path, String accessToken) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .GET();
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        HttpResponse<byte[]> response = httpClient.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    protected String registerMember(String email) throws Exception {
        JsonNode response = exchange(
                HttpMethod.POST,
                "/api/v1/auth/register",
                null,
                Map.of("email", email, "password", PASSWORD, "fullName", "Harness Member"),
                201
        );
        return response.path("data").path("user").path("id").asText();
    }

    protected String login(String email, String password) throws Exception {
        JsonNode response = exchange(
                HttpMethod.POST,
                "/api/v1/auth/login",
                null,
                Map.of("email", email, "password", password),
                200
        );
        return response.path("data").path("accessToken").asText();
    }

    protected User createUser(UserRole role, String email) {
        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setFullName("Harness " + role.name());
        user.setRole(role);
        user.setAccountStatus(AccountStatus.ACTIVE);
        user.setEmailVerifiedAt(java.time.Instant.now());
        return userRepository.saveAndFlush(user);
    }

    protected void verifyUserEmail(String email) {
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        user.setEmailVerifiedAt(java.time.Instant.now());
        userRepository.saveAndFlush(user);
    }

    protected MembershipPackage createPackage() {
        MembershipPackage membershipPackage = new MembershipPackage();
        membershipPackage.setName("Harness Package " + UUID.randomUUID());
        membershipPackage.setDescription("Integration test package");
        membershipPackage.setPrice(new BigDecimal("120000.00"));
        membershipPackage.setDurationDays(30);
        membershipPackage.setSessionLimit(4);
        membershipPackage.setIsActive(true);
        return membershipPackageRepository.saveAndFlush(membershipPackage);
    }

    protected String uniqueEmail(String label) {
        return label + "-" + UUID.randomUUID() + "@sportscenter.local";
    }

    private void clearDedicatedTestDatabase() {
        if (!databaseUrl.matches(TEST_DATABASE_URL_PATTERN)) {
            throw new IllegalStateException(
                    "API harness may only clear data from the local sports_center_test database"
            );
        }
        jdbcTemplate.execute(
                "TRUNCATE TABLE users, membership_packages, disciplines, rooms RESTART IDENTITY CASCADE"
        );
    }
}
