package fpt.sportcentermanagement.modules.pt.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityCopyRequest;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityCopyResponse;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityRequest;
import fpt.sportcentermanagement.modules.pt.dto.AvailabilityResponse;
import fpt.sportcentermanagement.modules.pt.dto.PtCoachResponse;
import fpt.sportcentermanagement.modules.pt.dto.PtSlotResponse;
import fpt.sportcentermanagement.modules.pt.service.PtAvailabilityService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/pt")
@Tag(name = "Personal training availability", description = "PT coaches, coach availability windows, and free slots")
public class PtAvailabilityController {

    private final PtAvailabilityService availabilityService;

    public PtAvailabilityController(PtAvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @GetMapping("/coaches")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List coaches currently offering PT (public profile only)")
    public ResponseEntity<ApiResponse<List<PtCoachResponse>>> listCoaches() {
        return ResponseEntity.ok(ApiResponse.success(availabilityService.listCoaches()));
    }

    @GetMapping("/coaches/{coachId}/slots")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Free PT start times for a coach on a date (15-minute grid, no booker details)")
    public ResponseEntity<ApiResponse<List<PtSlotResponse>>> slots(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long coachId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long subscriptionId,
            @RequestParam(required = false) Integer durationMinutes) {
        return ResponseEntity.ok(ApiResponse.success(availabilityService.findSlots(
                principal.getId(), principal.getRole(), coachId, date, subscriptionId, durationMinutes
        )));
    }

    @PostMapping("/availabilities")
    @PreAuthorize("hasAnyRole('COACH', 'MANAGER')")
    @Operation(summary = "Add a free time window (COACH for self, MANAGER for any coach via coachId)")
    public ResponseEntity<ApiResponse<AvailabilityResponse>> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AvailabilityRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Availability created",
                availabilityService.create(principal.getId(), principal.getRole(), request)
        ));
    }

    @PostMapping("/availabilities/copy")
    @PreAuthorize("hasAnyRole('COACH', 'MANAGER')")
    @Operation(summary = "Copy all windows of one date to several other dates (overlapping ones are skipped)")
    public ResponseEntity<ApiResponse<AvailabilityCopyResponse>> copy(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AvailabilityCopyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Availability copied",
                availabilityService.copy(principal.getId(), principal.getRole(), request)
        ));
    }

    @GetMapping("/availabilities")
    @PreAuthorize("hasAnyRole('COACH', 'MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "List availability windows (COACH sees own; staff can filter by coachId)")
    public ResponseEntity<ApiResponse<List<AvailabilityResponse>>> list(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long coachId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.ok(ApiResponse.success(availabilityService.list(
                principal.getId(), principal.getRole(), coachId, fromDate, toDate
        )));
    }

    @DeleteMapping("/availabilities/{id}")
    @PreAuthorize("hasAnyRole('COACH', 'MANAGER')")
    @Operation(summary = "Remove an availability window (blocked while confirmed PT bookings exist inside it)")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        availabilityService.delete(principal.getId(), principal.getRole(), id);
        return ResponseEntity.ok(ApiResponse.success("Availability removed", null));
    }
}
