package fpt.sportcentermanagement.modules.user.controller;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.common.response.PagedResponse;
import fpt.sportcentermanagement.modules.user.dto.CreateUserRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateMyProfileRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateUserRoleRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateUserStatusRequest;
import fpt.sportcentermanagement.modules.user.dto.UserDetailResponse;
import fpt.sportcentermanagement.modules.user.dto.UserSummaryResponse;
import fpt.sportcentermanagement.modules.user.service.UserService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * User account and role-specific profile management endpoints.
 */
@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "Self profile, staff directory, role assignment, status control, and soft delete")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user and profile")
    public ResponseEntity<ApiResponse<UserDetailResponse>> getMe(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(userService.getCurrentUser(principal.getId())));
    }

    @PatchMapping("/me")
    @Operation(summary = "Update current authenticated user and role profile")
    public ResponseEntity<ApiResponse<UserDetailResponse>> updateMe(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody UpdateMyProfileRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Profile updated successfully",
                userService.updateMyProfile(principal.getId(), request)
        ));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "List non-deleted users with optional role, status, and keyword filters")
    public ResponseEntity<ApiResponse<PagedResponse<UserSummaryResponse>>> listUsers(
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) String keyword,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(userService.listUsers(role, status, keyword, pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST') or #id == authentication.principal.id")
    @Operation(summary = "Get user detail by id")
    public ResponseEntity<ApiResponse<UserDetailResponse>> getUserById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(userService.getUserById(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER') or (hasRole('RECEPTIONIST') and #request.role()?.name() == 'MEMBER')")
    @Operation(summary = "Create a user account (MANAGER creates any role; RECEPTIONIST creates MEMBER only)")
    public ResponseEntity<ApiResponse<UserDetailResponse>> createUser(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateUserRequest request) {
        UserDetailResponse created = userService.createUser(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("User created successfully", created));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Assign user role and record ROLE_CHANGE in audit logs (MANAGER only)")
    public ResponseEntity<ApiResponse<UserDetailResponse>> updateUserRole(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserRoleRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "User role updated successfully",
                userService.updateUserRole(principal.getId(), id, request)
        ));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Update user account status (ACTIVE, INACTIVE, LOCKED) (MANAGER only)")
    public ResponseEntity<ApiResponse<UserDetailResponse>> updateUserStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody UpdateUserStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "User status updated successfully",
                userService.updateUserStatus(principal.getId(), id, request)
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Soft-delete a user account (MANAGER only)")
    public ResponseEntity<ApiResponse<Void>> softDeleteUser(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        userService.softDeleteUser(principal.getId(), id);
        return ResponseEntity.ok(ApiResponse.success("User deleted successfully", null));
    }
}
