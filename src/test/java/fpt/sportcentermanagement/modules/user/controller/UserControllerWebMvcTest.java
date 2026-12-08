package fpt.sportcentermanagement.modules.user.controller;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.response.PagedResponse;
import fpt.sportcentermanagement.config.CorsConfig;
import fpt.sportcentermanagement.modules.user.dto.CreateUserRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateUserRoleRequest;
import fpt.sportcentermanagement.modules.user.dto.UserDetailResponse;
import fpt.sportcentermanagement.modules.user.dto.UserSummaryResponse;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.service.UserService;
import fpt.sportcentermanagement.security.JwtService;
import fpt.sportcentermanagement.security.SecurityConfig;
import fpt.sportcentermanagement.security.UserDetailsServiceImpl;
import fpt.sportcentermanagement.security.UserPrincipal;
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
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
@Import({SecurityConfig.class, CorsConfig.class})
@ActiveProfiles("test")
class UserControllerWebMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private UserService userService;
    @MockitoBean private JwtService jwtService;
    @MockitoBean private UserDetailsServiceImpl userDetailsService;

    @Test
    void unauthenticatedAccessToUsersMeReturns401Json() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void memberCanReadOwnProfileButCannotAssignRoleOrListUsers() throws Exception {
        UserPrincipal memberPrincipal = principal(10L, "member@example.com", UserRole.MEMBER);
        when(userService.getCurrentUser(10L)).thenReturn(detail(10L, "member@example.com", UserRole.MEMBER));

        mockMvc.perform(get("/api/v1/users/me").with(user(memberPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(10))
                .andExpect(jsonPath("$.data.role").value("MEMBER"));

        mockMvc.perform(get("/api/v1/users").with(user(memberPrincipal)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(patch("/api/v1/users/11/role")
                        .with(user(memberPrincipal))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRoleRequest(UserRole.COACH))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void receptionistCanListUsersButCannotCreateUser() throws Exception {
        UserPrincipal receptionist = principal(20L, "reception@example.com", UserRole.RECEPTIONIST);
        PagedResponse<UserSummaryResponse> page = new PagedResponse<>(
                List.of(new UserSummaryResponse(10L, "member@example.com", "Member", null, UserRole.MEMBER, AccountStatus.ACTIVE, null)),
                0, 20, 1, 1, true
        );
        when(userService.listUsers(any(), any(), any(), any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/users").with(user(receptionist)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].email").value("member@example.com"));

        CreateUserRequest createReq = new CreateUserRequest(
                "newstaff@example.com", "StrongPass@123", "New Staff", null,
                UserRole.COACH, AccountStatus.ACTIVE, null, null, "Yoga", null
        );
        mockMvc.perform(post("/api/v1/users")
                        .with(user(receptionist))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isForbidden());

        CreateUserRequest createMemberReq = new CreateUserRequest(
                "walkin@example.com", "StrongPass@123", "Walk-in Member", "0901234567",
                UserRole.MEMBER, AccountStatus.ACTIVE, "Fitness", "BEGINNER", null, null
        );
        when(userService.createUser(eq(20L), any(CreateUserRequest.class)))
                .thenReturn(detail(21L, "walkin@example.com", UserRole.MEMBER));
        mockMvc.perform(post("/api/v1/users")
                        .with(user(receptionist))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createMemberReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("MEMBER"));
    }

    @Test
    void managerCanCreateUserAndUpdateRole() throws Exception {
        UserPrincipal manager = principal(1L, "manager@example.com", UserRole.MANAGER);
        when(userService.createUser(eq(1L), any(CreateUserRequest.class)))
                .thenReturn(detail(30L, "newcoach@example.com", UserRole.COACH));
        when(userService.updateUserRole(eq(1L), eq(30L), any(UpdateUserRoleRequest.class)))
                .thenReturn(detail(30L, "newcoach@example.com", UserRole.RECEPTIONIST));

        CreateUserRequest createReq = new CreateUserRequest(
                "newcoach@example.com", "StrongPass@123", "New Coach", null,
                UserRole.COACH, AccountStatus.ACTIVE, null, null, "Yoga", null
        );
        mockMvc.perform(post("/api/v1/users")
                        .with(user(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.role").value("COACH"));

        mockMvc.perform(patch("/api/v1/users/30/role")
                        .with(user(manager))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserRoleRequest(UserRole.RECEPTIONIST))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("RECEPTIONIST"));
    }

    private UserPrincipal principal(Long id, String email, UserRole role) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setPassword("encoded");
        u.setRole(role);
        u.setAccountStatus(AccountStatus.ACTIVE);
        return UserPrincipal.from(u);
    }

    private UserDetailResponse detail(Long id, String email, UserRole role) {
        return new UserDetailResponse(
                id, email, "User " + id, null, role, AccountStatus.ACTIVE,
                null, Instant.now(), Instant.now(), null, null
        );
    }
}
