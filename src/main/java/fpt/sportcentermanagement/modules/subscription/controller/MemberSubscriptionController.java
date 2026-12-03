package fpt.sportcentermanagement.modules.subscription.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.subscription.dto.CreateSubscriptionRequest;
import fpt.sportcentermanagement.modules.subscription.dto.MemberSubscriptionResponse;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/subscriptions")
public class MemberSubscriptionController {

    private final MemberSubscriptionService memberSubscriptionService;

    public MemberSubscriptionController(MemberSubscriptionService memberSubscriptionService) {
        this.memberSubscriptionService = memberSubscriptionService;
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<MemberSubscriptionResponse>> purchaseForSelf(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateSubscriptionRequest request) {
        MemberSubscriptionResponse response = memberSubscriptionService.createPendingSubscription(
                Long.valueOf(jwt.getSubject()),
                request.membershipPackageId()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Subscription created; payment is required", response));
    }

    @PostMapping("/members/{memberId}")
    @PreAuthorize("hasAnyRole('CENTER_MANAGER', 'RECEPTIONIST')")
    public ResponseEntity<ApiResponse<MemberSubscriptionResponse>> purchaseForMember(
            @PathVariable Long memberId,
            @Valid @RequestBody CreateSubscriptionRequest request) {
        MemberSubscriptionResponse response = memberSubscriptionService.createPendingSubscription(
                memberId,
                request.membershipPackageId()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Subscription created; payment is required", response));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<MemberSubscriptionResponse>> getMySubscriptions(
            @AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(
                memberSubscriptionService.getSubscriptionsForMember(Long.valueOf(jwt.getSubject()))
        );
    }

    @GetMapping("/members/{memberId}")
    @PreAuthorize("hasAnyRole('CENTER_MANAGER', 'RECEPTIONIST')")
    public ApiResponse<List<MemberSubscriptionResponse>> getMemberSubscriptions(
            @PathVariable Long memberId) {
        return ApiResponse.success(memberSubscriptionService.getSubscriptionsForMember(memberId));
    }
}
