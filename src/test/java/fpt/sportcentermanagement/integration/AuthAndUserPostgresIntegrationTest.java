package fpt.sportcentermanagement.integration;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.audit.entity.AuditLog;
import fpt.sportcentermanagement.modules.audit.repository.AuditLogRepository;
import fpt.sportcentermanagement.modules.auth.dto.ForgotPasswordRequest;
import fpt.sportcentermanagement.modules.auth.dto.LoginRequest;
import fpt.sportcentermanagement.modules.auth.dto.LogoutRequest;
import fpt.sportcentermanagement.modules.auth.dto.RefreshTokenRequest;
import fpt.sportcentermanagement.modules.auth.dto.RegisterRequest;
import fpt.sportcentermanagement.modules.auth.dto.ResetPasswordRequest;
import fpt.sportcentermanagement.modules.auth.entity.PasswordResetToken;
import fpt.sportcentermanagement.modules.auth.repository.PasswordResetTokenRepository;
import fpt.sportcentermanagement.modules.auth.repository.RefreshTokenRepository;
import fpt.sportcentermanagement.modules.user.dto.CreateUserRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateMyProfileRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateUserRoleRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateUserStatusRequest;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.CoachProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import fpt.sportcentermanagement.security.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "pgtest"})
class AuthAndUserPostgresIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private MemberProfileRepository memberProfileRepository;
    @Autowired private CoachProfileRepository coachProfileRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @AfterEach
    void cleanup() {
        auditLogRepository.deleteAll();
        passwordResetTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        memberProfileRepository.deleteAll();
        coachProfileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void fullAuthFlowRegisterLoginRefreshLogoutAndResetPasswordWithRealPostgres() throws Exception {
        RegisterRequest registerReq = new RegisterRequest(
                "Member.Flow@Example.COM", "Secret@123", "Flow Member", "0901112222"
        );
        MvcResult registerRes = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registerReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.user.email").value("member.flow@example.com"))
                .andExpect(jsonPath("$.data.user.role").value("MEMBER"))
                .andReturn();

        JsonNode regData = objectMapper.readTree(registerRes.getResponse().getContentAsString()).get("data");
        String accessToken = regData.get("accessToken").asText();
        String refreshToken1 = regData.get("refreshToken").asText();
        long memberId = regData.get("user").get("id").asLong();

        // Use JWT access token on protected self endpoints
        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("member.flow@example.com"));

        UpdateMyProfileRequest updateMe = new UpdateMyProfileRequest(
                "Flow Member Updated", "0909990000", "Build strength", "INTERMEDIATE", null, null
        );
        mockMvc.perform(patch("/api/v1/users/me")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateMe)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Flow Member Updated"))
                .andExpect(jsonPath("$.data.memberProfile.fitnessGoal").value("Build strength"));

        // Rotate refresh token
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken1))))
                .andExpect(status().isOk())
                .andReturn();
        String refreshToken2 = objectMapper.readTree(refreshRes.getResponse().getContentAsString())
                .get("data").get("refreshToken").asText();
        assertThat(refreshToken2).isNotEqualTo(refreshToken1);

        // Reuse of old refresh token fails and revokes family
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken1))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken2))))
                .andExpect(status().isUnauthorized());

        // Unverified self-registered member cannot log in until email is verified
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("member.flow@example.com", "Secret@123"))))
                .andExpect(status().isForbidden());

        User registeredMember = userRepository.findById(memberId).orElseThrow();
        registeredMember.setEmailVerifiedAt(Instant.now());
        userRepository.saveAndFlush(registeredMember);

        // Login again & logout cleanly
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("member.flow@example.com", "Secret@123"))))
                .andExpect(status().isOk())
                .andReturn();
        String refreshToken3 = objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .get("data").get("refreshToken").asText();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LogoutRequest(refreshToken3))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RefreshTokenRequest(refreshToken3))))
                .andExpect(status().isUnauthorized());

        // Forgot & Reset Password (issue known raw token mapped to SHA-256 hash in DB after calling endpoint)
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest("member.flow@example.com"))))
                .andExpect(status().isOk());

        List<PasswordResetToken> resetTokens = passwordResetTokenRepository.findAll();
        assertThat(resetTokens).hasSize(1);
        assertThat(resetTokens.get(0).getUser().getId()).isEqualTo(memberId);

        String rawResetToken = jwtService.generateOpaqueToken();
        PasswordResetToken testResetToken = new PasswordResetToken();
        testResetToken.setUser(resetTokens.get(0).getUser());
        testResetToken.setTokenHash(jwtService.hashToken(rawResetToken));
        testResetToken.setExpiresAt(Instant.now().plusSeconds(600));
        passwordResetTokenRepository.save(testResetToken);

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(rawResetToken, "NewSecret@123"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("member.flow@example.com", "Secret@123"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("member.flow@example.com", "NewSecret@123"))))
                .andExpect(status().isOk());
    }

    @Test
    void managerRbacUserCreationRoleChangeAuditStatusLockAndSoftDeleteWithRealPostgres() throws Exception {
        User manager = new User();
        manager.setEmail("manager.it@example.com");
        manager.setPassword(passwordEncoder.encode("Manager@123"));
        manager.setFullName("Center Manager");
        manager.setRole(UserRole.MANAGER);
        manager.setAccountStatus(AccountStatus.ACTIVE);
        manager.setEmailVerifiedAt(Instant.now());
        manager = userRepository.save(manager);

        MvcResult mgrLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("manager.it@example.com", "Manager@123"))))
                .andExpect(status().isOk())
                .andReturn();
        String managerToken = objectMapper.readTree(mgrLogin.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();

        // Manager creates a Coach
        CreateUserRequest createCoach = new CreateUserRequest(
                "coach.it@example.com", "Coach@123", "Coach IT", "0903334444",
                UserRole.COACH, AccountStatus.ACTIVE, null, null, "Yoga", "RYT-500"
        );
        MvcResult createRes = mockMvc.perform(post("/api/v1/users")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createCoach)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("COACH"))
                .andExpect(jsonPath("$.data.coachProfile.specialization").value("Yoga"))
                .andReturn();
        long targetUserId = objectMapper.readTree(createRes.getResponse().getContentAsString())
                .get("data").get("id").asLong();

        // Coach cannot access manager role endpoint
        MvcResult coachLogin = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("coach.it@example.com", "Coach@123"))))
                .andExpect(status().isOk())
                .andReturn();
        String coachToken = objectMapper.readTree(coachLogin.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();

        mockMvc.perform(patch("/api/v1/users/" + targetUserId + "/role")
                        .header("Authorization", "Bearer " + coachToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRoleRequest(UserRole.MANAGER))))
                .andExpect(status().isForbidden());

        // Manager updates Coach role to Receptionist -> AuditLog records ROLE_CHANGE and stale coachProfile is not returned
        mockMvc.perform(patch("/api/v1/users/" + targetUserId + "/role")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRoleRequest(UserRole.RECEPTIONIST))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("RECEPTIONIST"))
                .andExpect(jsonPath("$.data.coachProfile").isEmpty());

        // Invalid sort property returns 400 Bad Request instead of 500
        mockMvc.perform(get("/api/v1/users?sort=nonExistentProperty")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        List<AuditLog> userAudits = auditLogRepository.findByEntityTypeAndEntityIdOrderByCreatedAtDesc("User", targetUserId);
        assertThat(userAudits)
                .extracting(AuditLog::getAction)
                .contains("ROLE_CHANGE", "USER_CREATED");
        AuditLog roleChangeAudit = userAudits.stream()
                .filter(a -> "ROLE_CHANGE".equals(a.getAction()))
                .findFirst()
                .orElseThrow();
        assertThat(roleChangeAudit.getActor().getId()).isEqualTo(manager.getId());
        assertThat(roleChangeAudit.getOldData()).containsEntry("role", "COACH");
        assertThat(roleChangeAudit.getNewData()).containsEntry("role", "RECEPTIONIST");

        // Manager locks user -> login rejected with 403 and JWT no longer works
        mockMvc.perform(patch("/api/v1/users/" + targetUserId + "/status")
                        .header("Authorization", "Bearer " + managerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserStatusRequest(AccountStatus.LOCKED))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountStatus").value("LOCKED"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("coach.it@example.com", "Coach@123"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/users/me")
                        .header("Authorization", "Bearer " + coachToken))
                .andExpect(status().isUnauthorized());

        // Manager soft-deletes user -> invisible from directory & getById returns 404
        mockMvc.perform(delete("/api/v1/users/" + targetUserId)
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/users/" + targetUserId)
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/users")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }
}
