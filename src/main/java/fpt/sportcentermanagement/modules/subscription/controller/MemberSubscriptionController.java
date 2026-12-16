package fpt.sportcentermanagement.modules.subscription.controller;

import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.subscription.dto.CreateSubscriptionRequest;
import fpt.sportcentermanagement.modules.subscription.dto.SubscriptionResponse;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/subscriptions")
@Tag(name = "Subscriptions", description = "Member and staff subscription purchase, renewal, and history")
public class MemberSubscriptionController {

    private final MemberSubscriptionService subscriptionService;

    public MemberSubscriptionController(MemberSubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Purchase a membership subscription (MEMBER)")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateSubscriptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Subscription created pending payment",
                subscriptionService.createPendingSubscription(principal.getId(), request)
        ));
    }

    @PostMapping("/members/{memberId}")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Create a pending subscription on behalf of a member (MANAGER/RECEPTIONIST)")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> createForMember(
            @PathVariable Long memberId,
            @Valid @RequestBody CreateSubscriptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Subscription created pending payment for member",
                subscriptionService.createPendingSubscriptionForMemberByStaff(memberId, request)
        ));
    }

    @PostMapping("/{subscriptionId}/renew")
    @PreAuthorize("hasAnyRole('MEMBER', 'MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Renew a subscription (MEMBER for self, or MANAGER/RECEPTIONIST at counter)")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> renew(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long subscriptionId) {
        SubscriptionResponse response = principal.getRole() == UserRole.MEMBER
                ? subscriptionService.renewSubscription(principal.getId(), subscriptionId)
                : subscriptionService.renewSubscriptionByStaff(subscriptionId, null);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Renewal created pending payment",
                response
        ));
    }

    @PostMapping("/members/{memberId}/{subscriptionId}/renew")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Renew a specific member subscription on behalf of the member (MANAGER/RECEPTIONIST)")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> renewForMember(
            @PathVariable Long memberId,
            @PathVariable Long subscriptionId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Renewal created pending payment for member",
                subscriptionService.renewSubscriptionByStaff(subscriptionId, memberId)
        ));
    }

    @PostMapping("/{subscriptionId}/cancel")
    @PreAuthorize("hasAnyRole('MEMBER', 'MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Cancel a pending-payment subscription so the member can choose another package")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> cancelPending(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long subscriptionId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Subscription cancelled",
                subscriptionService.cancelPendingSubscription(
                        principal.getId(),
                        principal.getRole(),
                        subscriptionId
                )
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "List the authenticated member's subscriptions")
    public ResponseEntity<ApiResponse<List<SubscriptionResponse>>> list(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(subscriptionService.listForMember(principal.getId())));
    }

    @GetMapping("/members/{memberId}")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "List subscriptions of a member (MANAGER/RECEPTIONIST)")
    public ResponseEntity<ApiResponse<List<SubscriptionResponse>>> listForMember(
            @PathVariable Long memberId) {
        return ResponseEntity.ok(ApiResponse.success(subscriptionService.listForMemberByStaff(memberId)));
    }
}
