package fpt.sportcentermanagement.modules.support.controller;

import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.support.dto.CreateSupportRequest;
import fpt.sportcentermanagement.modules.support.dto.SupportRequestResponse;
import fpt.sportcentermanagement.modules.support.dto.UpdateSupportRequestStatus;
import fpt.sportcentermanagement.modules.support.service.SupportRequestService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/support-requests")
@Tag(name = "Support requests", description = "Member support tickets and staff handling workflow")
public class SupportRequestController {

    private final SupportRequestService supportRequestService;

    public SupportRequestController(SupportRequestService supportRequestService) {
        this.supportRequestService = supportRequestService;
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<SupportRequestResponse>> createForMe(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateSupportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Support request created",
                supportRequestService.createForMember(principal.getId(), principal.getId(), request)
        ));
    }

    @PostMapping("/members/{memberId}")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    public ResponseEntity<ApiResponse<SupportRequestResponse>> createForMember(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long memberId,
            @Valid @RequestBody CreateSupportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Support request created",
                supportRequestService.createForMember(memberId, principal.getId(), request)
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<List<SupportRequestResponse>>> listMyRequests(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(supportRequestService.listForMember(principal.getId())));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    public ResponseEntity<ApiResponse<List<SupportRequestResponse>>> listForStaff(
            @RequestParam(required = false) SupportRequestStatus status) {
        return ResponseEntity.ok(ApiResponse.success(supportRequestService.listForStaff(status)));
    }

    @GetMapping("/{requestId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<SupportRequestResponse>> get(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long requestId) {
        return ResponseEntity.ok(ApiResponse.success(
                supportRequestService.get(requestId, principal.getId(), principal.getRole())
        ));
    }

    @PatchMapping("/{requestId}/status")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    public ResponseEntity<ApiResponse<SupportRequestResponse>> updateStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long requestId,
            @Valid @RequestBody UpdateSupportRequestStatus update) {
        return ResponseEntity.ok(ApiResponse.success(
                supportRequestService.updateStatus(requestId, principal.getId(), update)
        ));
    }
}
