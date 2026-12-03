package fpt.sportcentermanagement.modules.membership.controller;

import fpt.sportcentermanagement.modules.membership.service.MembershipPackageService;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageRequest;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/membership-packages")
public class MembershipPackageController {

    private final MembershipPackageService membershipPackageService;

    public MembershipPackageController(MembershipPackageService membershipPackageService) {
        this.membershipPackageService = membershipPackageService;
    }

    @GetMapping
    public ApiResponse<List<MembershipPackageResponse>> getAvailablePackages() {
        return ApiResponse.success(membershipPackageService.getAvailablePackages());
    }

    @GetMapping("/manage")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<List<MembershipPackageResponse>> getAllPackages() {
        return ApiResponse.success(membershipPackageService.getAllPackages());
    }

    @PostMapping
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ResponseEntity<ApiResponse<MembershipPackageResponse>> createPackage(
            @Valid @RequestBody MembershipPackageRequest request) {
        MembershipPackageResponse response = membershipPackageService.createPackage(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Membership package created", response));
    }

    @PutMapping("/{packageId}")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<MembershipPackageResponse> updatePackage(
            @PathVariable Long packageId,
            @Valid @RequestBody MembershipPackageRequest request) {
        return ApiResponse.success(membershipPackageService.updatePackage(packageId, request));
    }

    @DeleteMapping("/{packageId}")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<Void> deactivatePackage(@PathVariable Long packageId) {
        membershipPackageService.deactivatePackage(packageId);
        return ApiResponse.success("Membership package deactivated", null);
    }
}
