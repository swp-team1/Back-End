package fpt.sportcentermanagement.modules.membership.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageRequest;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageResponse;
import fpt.sportcentermanagement.modules.membership.service.MembershipPackageService;
import io.swagger.v3.oas.annotations.tags.Tag;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/membership-packages")
@Tag(name = "Membership packages", description = "Package catalog and manager CRUD")
public class MembershipPackageController {

    private final MembershipPackageService packageService;

    public MembershipPackageController(MembershipPackageService packageService) {
        this.packageService = packageService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<MembershipPackageResponse>>> listActivePackages(
            @RequestParam(required = false) PackageType packageType) {
        return ResponseEntity.ok(ApiResponse.success(packageService.listActivePackages(packageType)));
    }

    @GetMapping("/manage")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<List<MembershipPackageResponse>>> listPackagesForManager(
            @RequestParam(required = false) PackageType packageType) {
        return ResponseEntity.ok(ApiResponse.success(packageService.listPackagesForManager(packageType)));
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<MembershipPackageResponse>> create(
            @Valid @RequestBody MembershipPackageRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Membership package created",
                packageService.create(request)
        ));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<MembershipPackageResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody MembershipPackageRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Membership package updated",
                packageService.update(id, request)
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    public ResponseEntity<ApiResponse<Void>> softDelete(@PathVariable Long id) {
        packageService.softDelete(id);
        return ResponseEntity.ok(ApiResponse.success("Membership package deleted", null));
    }
}
