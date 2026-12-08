package fpt.sportcentermanagement.modules.auth.controller;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.OtpPurpose;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.config.CorsConfig;
import fpt.sportcentermanagement.modules.auth.dto.AuthResponse;
import fpt.sportcentermanagement.modules.auth.dto.LoginRequest;
import fpt.sportcentermanagement.modules.auth.dto.RegisterRequest;
import fpt.sportcentermanagement.modules.auth.dto.SendOtpRequest;
import fpt.sportcentermanagement.modules.auth.dto.VerifyOtpRequest;
import fpt.sportcentermanagement.modules.auth.dto.VerifyOtpResponse;
import fpt.sportcentermanagement.modules.auth.service.AuthService;
import fpt.sportcentermanagement.modules.auth.service.EmailOtpService;
import fpt.sportcentermanagement.modules.user.dto.UserSummaryResponse;
import fpt.sportcentermanagement.security.JwtService;
import fpt.sportcentermanagement.security.SecurityConfig;
import fpt.sportcentermanagement.security.UserDetailsServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, CorsConfig.class})
@ActiveProfiles("test")
class AuthControllerWebMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private AuthService authService;
    @MockitoBean private EmailOtpService emailOtpService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private UserDetailsServiceImpl userDetailsService;

    @Test
    void registerPermitsPublicRequestAndReturnsCreatedApiResponse() throws Exception {
        UserSummaryResponse userDto = new UserSummaryResponse(
                1L, "member@example.com", "Member One", "0901234567", UserRole.MEMBER, AccountStatus.ACTIVE, null
        );
        AuthResponse authResponse = new AuthResponse("jwt-access", "raw-refresh", "Bearer", 900L, userDto);
        when(authService.register(any(RegisterRequest.class))).thenReturn(authResponse);

        RegisterRequest request = new RegisterRequest("member@example.com", "Secret@123", "Member One", "0901234567");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.accessToken").value("jwt-access"))
                .andExpect(jsonPath("$.data.user.role").value("MEMBER"));
    }

    @Test
    void registerReturnsValidationErrorsForInvalidPayload() throws Exception {
        RegisterRequest invalid = new RegisterRequest("not-an-email", "short", "", null);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    void registerRejectsPasswordLongerThan72CharactersWith400() throws Exception {
        RegisterRequest tooLong = new RegisterRequest(
                "longpass@example.com", "a".repeat(73), "Long Password", null
        );

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(tooLong)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.errors[0].field").value("password"));
    }

    @Test
    void loginPermitsPublicRequestAndReturnsTokens() throws Exception {
        UserSummaryResponse userDto = new UserSummaryResponse(
                2L, "coach@example.com", "Coach One", null, UserRole.COACH, AccountStatus.ACTIVE, null
        );
        AuthResponse authResponse = new AuthResponse("jwt-access", "raw-refresh", "Bearer", 900L, userDto);
        when(authService.login(any(LoginRequest.class))).thenReturn(authResponse);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("coach@example.com", "Secret@123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.user.role").value("COACH"));
    }

    @Test
    void sendAndVerifyOtpEndpointsArePublicAndValidateFormat() throws Exception {
        SendOtpRequest sendReq = new SendOtpRequest("member@example.com", OtpPurpose.EMAIL_VERIFICATION);
        mockMvc.perform(post("/api/v1/auth/otp/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        VerifyOtpResponse verifyResp = new VerifyOtpResponse(
                "member@example.com", OtpPurpose.EMAIL_VERIFICATION, true, Instant.now()
        );
        when(emailOtpService.verifyOtp(any(VerifyOtpRequest.class))).thenReturn(verifyResp);

        mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new VerifyOtpRequest("member@example.com", OtpPurpose.EMAIL_VERIFICATION, "123456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verified").value(true));

        mockMvc.perform(post("/api/v1/auth/otp/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new VerifyOtpRequest("member@example.com", OtpPurpose.EMAIL_VERIFICATION, "12345"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}
