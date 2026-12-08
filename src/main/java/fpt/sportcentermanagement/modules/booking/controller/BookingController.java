package fpt.sportcentermanagement.modules.booking.controller;

import fpt.sportcentermanagement.common.enums.BookingStatus;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.booking.dto.BookingResponse;
import fpt.sportcentermanagement.modules.booking.dto.CancelBookingRequest;
import fpt.sportcentermanagement.modules.booking.dto.CreateBookingRequest;
import fpt.sportcentermanagement.modules.booking.dto.StaffCreateBookingRequest;
import fpt.sportcentermanagement.modules.booking.service.BookingService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/bookings")
@Tag(name = "Bookings", description = "Member and staff class-session booking and cancellation operations")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Book a scheduled class session using an active subscription")
    public ResponseEntity<ApiResponse<BookingResponse>> createBooking(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateBookingRequest request) {
        BookingResponse booking = bookingService.createBooking(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Booking created successfully", booking));
    }

    @PostMapping("/staff")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Book a scheduled class session on behalf of a member (MANAGER/RECEPTIONIST)")
    public ResponseEntity<ApiResponse<BookingResponse>> createBookingForMember(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody StaffCreateBookingRequest request) {
        BookingResponse booking = bookingService.createBookingForMemberByStaff(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Booking created successfully for member", booking));
    }

    @PostMapping("/{bookingId}/cancel")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "Cancel the authenticated member's booking and refund credit per BR07")
    public ResponseEntity<ApiResponse<BookingResponse>> cancelMyBooking(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long bookingId,
            @Valid @RequestBody(required = false) CancelBookingRequest request) {
        String reason = request != null ? request.cancellationReason() : null;
        return ResponseEntity.ok(ApiResponse.success(
                "Booking cancelled successfully",
                bookingService.cancelBooking(principal.getId(), bookingId, reason)
        ));
    }

    @PostMapping("/{bookingId}/staff-cancel")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "Cancel a member's booking on their behalf (MANAGER/RECEPTIONIST)")
    public ResponseEntity<ApiResponse<BookingResponse>> cancelBookingByStaff(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long bookingId,
            @Valid @RequestBody(required = false) CancelBookingRequest request) {
        String reason = request != null ? request.cancellationReason() : null;
        return ResponseEntity.ok(ApiResponse.success(
                "Booking cancelled successfully by staff",
                bookingService.cancelBookingByStaff(principal.getId(), bookingId, reason)
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    @Operation(summary = "List the authenticated member's bookings")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> getMyBookings(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(bookingService.getBookingsForMember(principal.getId())));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST')")
    @Operation(summary = "List center bookings with optional member, session, and status filters")
    public ResponseEntity<ApiResponse<List<BookingResponse>>> listBookingsForStaff(
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) Long classSessionId,
            @RequestParam(required = false) BookingStatus status) {
        return ResponseEntity.ok(ApiResponse.success(
                bookingService.listBookingsForStaff(memberId, classSessionId, status)
        ));
    }
}
