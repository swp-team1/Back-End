package fpt.sportcentermanagement.modules.classmanagement.controller;

import fpt.sportcentermanagement.common.enums.ClassSessionStatus;
import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.SessionStudentResponse;
import fpt.sportcentermanagement.modules.classmanagement.service.ClassSessionService;
import fpt.sportcentermanagement.modules.classmanagement.service.SessionRosterService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/class-sessions")
@Tag(name = "Class sessions", description = "Concrete class session CRUD and weekly schedule")
public class ClassSessionController {

    private final ClassSessionService sessionService;
    private final SessionRosterService rosterService;

    public ClassSessionController(ClassSessionService sessionService, SessionRosterService rosterService) {
        this.sessionService = sessionService;
        this.rosterService = rosterService;
    }

    @GetMapping("/{id}/students")
    @PreAuthorize("hasAnyRole('MANAGER', 'RECEPTIONIST', 'COACH')")
    @Operation(summary = "List confirmed students of a session (FR-26; COACH only for sessions they teach)")
    public ResponseEntity<ApiResponse<List<SessionStudentResponse>>> listStudents(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                rosterService.listStudents(principal.getId(), principal.getRole(), id)
        ));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List class sessions with optional date range and facility/coach filters")
    public ResponseEntity<ApiResponse<List<ClassSessionResponse>>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long sportClassId,
            @RequestParam(required = false) Long disciplineId,
            @RequestParam(required = false) Long roomId,
            @RequestParam(required = false) Long coachId,
            @RequestParam(required = false) ClassSessionStatus status) {
        return ResponseEntity.ok(ApiResponse.success(
                sessionService.list(startDate, endDate, sportClassId, disciplineId, roomId, coachId, status)
        ));
    }

    @GetMapping("/weekly")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get 7-day weekly class schedule starting at weekStart (defaults to current Monday)")
    public ResponseEntity<ApiResponse<List<ClassSessionResponse>>> weeklySchedule(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @RequestParam(required = false) Long sportClassId,
            @RequestParam(required = false) Long disciplineId,
            @RequestParam(required = false) Long roomId,
            @RequestParam(required = false) Long coachId) {
        return ResponseEntity.ok(ApiResponse.success(
                sessionService.getWeeklySchedule(weekStart, sportClassId, disciplineId, roomId, coachId)
        ));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get class session detail")
    public ResponseEntity<ApiResponse<ClassSessionResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(sessionService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Create a class session with room and coach conflict validation (MANAGER only)")
    public ResponseEntity<ApiResponse<ClassSessionResponse>> create(@Valid @RequestBody ClassSessionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Class session created", sessionService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Update a class session with conflict validation and member notifications (MANAGER only)")
    public ResponseEntity<ApiResponse<ClassSessionResponse>> update(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody ClassSessionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Class session updated",
                sessionService.update(id, principal.getId(), request)
        ));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Soft-delete and cancel a class session, refunding booked member credits (MANAGER only)")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        sessionService.delete(id, principal.getId());
        return ResponseEntity.ok(ApiResponse.success("Class session deleted", null));
    }
}
