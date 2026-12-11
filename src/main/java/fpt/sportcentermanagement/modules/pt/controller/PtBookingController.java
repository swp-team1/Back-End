package fpt.sportcentermanagement.modules.pt.controller;

import fpt.sportcentermanagement.common.enums.PtBookingStatus;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.booking.dto.CancelBookingRequest;
import fpt.sportcentermanagement.modules.pt.dto.PtBookingRequest;
import fpt.sportcentermanagement.modules.pt.dto.PtBookingResponse;
import fpt.sportcentermanagement.modules.pt.dto.PtStaffBookingRequest;
import fpt.sportcentermanagement.modules.pt.dto.PtStatusUpdateRequest;
import fpt.sportcentermanagement.modules.pt.service.PtBookingService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/pt/bookings")
@Tag(name = "Personal training bookings", description = "PT 1-1 booking, cancellation, completion, and history")
public class PtBookingController {

    private final PtBookingService bookingService;

    public PtBookingController(PtBookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Book a PT session with a PT subscription (confirmed immediately, deducts one credit)")
    public ResponseEntity<ApiResponse<PtBookingResponse>> create(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody PtBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "PT booking confirmed",
                bookingService.createForMember(principal.getId(), request)
        ));
    }

    @PostMapping("/staff")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Book a PT session on behalf of a member (MANAGER/RECEPTIONIST)")
    public ResponseEntity<ApiResponse<PtBookingResponse>> createForMember(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody PtStaffBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "PT booking confirmed for member",
                bookingService.createForMemberByStaff(principal.getId(), request)
        ));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('MEMBER', 'RECEPTIONIST', 'COACH', 'MANAGER')")
    @Operation(summary = "Cancel a PT booking (member/receptionist >= 12h before; coach/manager anytime with refund)")
    public ResponseEntity<ApiResponse<PtBookingResponse>> cancel(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CancelBookingRequest request) {
        String reason = request != null ? request.cancellationReason() : null;
        return ResponseEntity.ok(ApiResponse.success(
                "PT booking cancelled",
                bookingService.cancel(principal.getId(), principal.getRole(), id, reason)
        ));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('COACH', 'MANAGER')")
    @Operation(summary = "Mark a started PT session COMPLETED or NO_SHOW (member no-show forfeits the credit)")
    public ResponseEntity<ApiResponse<PtBookingResponse>> updateStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody PtStatusUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "PT booking updated",
                bookingService.updateStatus(principal.getId(), principal.getRole(), id, request.status(), request.notes())
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "List the authenticated member's PT bookings")
    public ResponseEntity<ApiResponse<List<PtBookingResponse>>> listMine(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) PtBookingStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.ok(ApiResponse.success(
                bookingService.listForMember(principal.getId(), status, fromDate, toDate)
        ));
    }

    @GetMapping("/coach/me")
    @PreAuthorize("hasRole('COACH')")
    @Operation(summary = "List the authenticated coach's PT appointments")
    public ResponseEntity<ApiResponse<List<PtBookingResponse>>> listForCoach(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) PtBookingStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.ok(ApiResponse.success(
                bookingService.listForCoach(principal.getId(), status, fromDate, toDate)
        ));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "List center PT bookings with member, coach, status, and date filters")
    public ResponseEntity<ApiResponse<List<PtBookingResponse>>> listForStaff(
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) Long coachId,
            @RequestParam(required = false) PtBookingStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.ok(ApiResponse.success(
                bookingService.listForStaff(memberId, coachId, status, fromDate, toDate)
        ));
    }
}
