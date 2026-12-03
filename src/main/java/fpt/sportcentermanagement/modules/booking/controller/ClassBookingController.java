package fpt.sportcentermanagement.modules.booking.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.booking.dto.BookingRosterResponse;
import fpt.sportcentermanagement.modules.booking.dto.CancelBookingRequest;
import fpt.sportcentermanagement.modules.booking.dto.ClassBookingResponse;
import fpt.sportcentermanagement.modules.booking.dto.CreateBookingRequest;
import fpt.sportcentermanagement.modules.booking.service.ClassBookingService;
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
@RequestMapping("/api/v1/bookings")
public class ClassBookingController {

    private final ClassBookingService classBookingService;

    public ClassBookingController(ClassBookingService classBookingService) {
        this.classBookingService = classBookingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<ClassBookingResponse>> bookForMyself(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                classBookingService.bookForMember(
                        Long.valueOf(jwt.getSubject()),
                        Long.valueOf(jwt.getSubject()),
                        request
                )
        ));
    }

    @PostMapping("/members/{memberId}")
    @PreAuthorize("hasAnyRole('RECEPTIONIST', 'CENTER_MANAGER')")
    public ResponseEntity<ApiResponse<ClassBookingResponse>> bookForMember(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long memberId,
            @Valid @RequestBody CreateBookingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                classBookingService.bookForMember(
                        Long.valueOf(jwt.getSubject()),
                        memberId,
                        request
                )
        ));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<ClassBookingResponse>> getMyBookings(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.success(classBookingService.getMemberBookings(Long.valueOf(jwt.getSubject())));
    }

    @PostMapping("/{bookingId}/cancel")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<ClassBookingResponse> cancelMyBooking(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long bookingId,
            @Valid @RequestBody CancelBookingRequest request) {
        return ApiResponse.success(classBookingService.cancelMemberBooking(
                Long.valueOf(jwt.getSubject()),
                bookingId,
                request
        ));
    }

    @PostMapping("/{bookingId}/cancel-by-staff")
    @PreAuthorize("hasAnyRole('RECEPTIONIST', 'CENTER_MANAGER')")
    public ApiResponse<ClassBookingResponse> cancelForMember(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long bookingId,
            @Valid @RequestBody CancelBookingRequest request) {
        return ApiResponse.success(classBookingService.cancelBookingForStaff(
                Long.valueOf(jwt.getSubject()),
                bookingId,
                request
        ));
    }

    @GetMapping("/sessions/{sessionId}/roster")
    @PreAuthorize("hasAnyRole('COACH', 'RECEPTIONIST', 'CENTER_MANAGER')")
    public ApiResponse<List<BookingRosterResponse>> getSessionRoster(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long sessionId) {
        return ApiResponse.success(classBookingService.getSessionRoster(
                Long.valueOf(jwt.getSubject()),
                sessionId
        ));
    }
}
