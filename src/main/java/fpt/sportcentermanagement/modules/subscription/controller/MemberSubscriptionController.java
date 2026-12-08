package fpt.sportcentermanagement.modules.subscription.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.subscription.dto.CreateSubscriptionRequest;
import fpt.sportcentermanagement.modules.subscription.dto.SubscriptionResponse;
import fpt.sportcentermanagement.modules.subscription.service.MemberSubscriptionService;
import fpt.sportcentermanagement.security.UserPrincipal;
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
@Tag(name = "Subscriptions", description = "Member subscription purchase and history")
@PreAuthorize("hasRole('MEMBER')")
public class MemberSubscriptionController {

    private final MemberSubscriptionService subscriptionService;

    public MemberSubscriptionController(MemberSubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<SubscriptionResponse>> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateSubscriptionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Subscription created pending payment",
                subscriptionService.createPendingSubscription(principal.getId(), request)
        ));
    }

    @PostMapping("/{subscriptionId}/renew")
    public ResponseEntity<ApiResponse<SubscriptionResponse>> renew(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long subscriptionId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Renewal created pending payment",
                subscriptionService.renewSubscription(principal.getId(), subscriptionId)
        ));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<SubscriptionResponse>>> list(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(subscriptionService.listForMember(principal.getId())));
    }
}
