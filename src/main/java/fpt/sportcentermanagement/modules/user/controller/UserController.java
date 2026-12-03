package fpt.sportcentermanagement.modules.user.controller;

import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.user.dto.CreateManagedUserRequest;
import fpt.sportcentermanagement.modules.user.dto.RegisterMemberRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateAccountStatusRequest;
import fpt.sportcentermanagement.modules.user.dto.UpdateMyProfileRequest;
import fpt.sportcentermanagement.modules.user.dto.UserResponse;
import fpt.sportcentermanagement.modules.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ApiResponse<UserResponse> getMyProfile(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(userService.getUser(userId(jwt)));
    }

    @PutMapping("/me")
    public ApiResponse<UserResponse> updateMyProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateMyProfileRequest request) {
        return ApiResponse.success(userService.updateMyProfile(userId(jwt), request));
    }

    @GetMapping
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<Page<UserResponse>> searchUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UserRole role,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return ApiResponse.success(userService.searchUsers(q, role, pageable));
    }

    @GetMapping("/members")
    @PreAuthorize("hasAnyRole('CENTER_MANAGER', 'RECEPTIONIST')")
    public ApiResponse<Page<UserResponse>> searchMembers(
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return ApiResponse.success(userService.searchMembers(q, pageable));
    }

    @GetMapping("/members/{memberId}")
    @PreAuthorize("hasAnyRole('CENTER_MANAGER', 'RECEPTIONIST')")
    public ApiResponse<UserResponse> getMember(@PathVariable Long memberId) {
        return ApiResponse.success(userService.getMember(memberId));
    }

    @PostMapping("/members")
    @PreAuthorize("hasAnyRole('CENTER_MANAGER', 'RECEPTIONIST')")
    public ResponseEntity<ApiResponse<UserResponse>> createMember(
            @Valid @RequestBody RegisterMemberRequest request) {
        UserResponse response = userService.registerMember(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Member created", response));
    }

    @PostMapping
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ResponseEntity<ApiResponse<UserResponse>> createManagedUser(
            @Valid @RequestBody CreateManagedUserRequest request) {
        UserResponse response = userService.createManagedUser(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("User created", response));
    }

    @PatchMapping("/{userId}/status")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<UserResponse> updateAccountStatus(
            @PathVariable Long userId,
            @Valid @RequestBody UpdateAccountStatusRequest request) {
        return ApiResponse.success(userService.updateAccountStatus(userId, request));
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
