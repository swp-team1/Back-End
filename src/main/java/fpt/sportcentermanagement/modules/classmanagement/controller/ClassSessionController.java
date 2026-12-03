package fpt.sportcentermanagement.modules.classmanagement.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.GenerateSessionsRequest;
import fpt.sportcentermanagement.modules.classmanagement.service.ClassManagementService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
@RequestMapping("/api/v1/class-sessions")
public class ClassSessionController {

    private final ClassManagementService classManagementService;

    public ClassSessionController(ClassManagementService classManagementService) {
        this.classManagementService = classManagementService;
    }

    @GetMapping
    public ApiResponse<List<ClassSessionResponse>> getSessions(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate throughDate) {
        return ApiResponse.success(classManagementService.getSessions(fromDate, throughDate));
    }

    @GetMapping("/coach/me")
    @PreAuthorize("hasRole('COACH')")
    public ApiResponse<List<ClassSessionResponse>> getMyCoachSchedule(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate throughDate) {
        return ApiResponse.success(classManagementService.getCoachSessions(
                Long.valueOf(jwt.getSubject()),
                fromDate,
                throughDate
        ));
    }

    @PostMapping
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ResponseEntity<ApiResponse<ClassSessionResponse>> createSession(
            @Valid @RequestBody ClassSessionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created(classManagementService.createSession(request)));
    }

    @PostMapping("/generate")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<List<ClassSessionResponse>> generateSessions(
            @Valid @RequestBody GenerateSessionsRequest request) {
        return ApiResponse.success(classManagementService.generateSessions(request));
    }

    @DeleteMapping("/{sessionId}")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<Void> cancelSession(
            @PathVariable Long sessionId,
            @AuthenticationPrincipal Jwt jwt) {
        classManagementService.cancelSession(sessionId, Long.valueOf(jwt.getSubject()));
        return ApiResponse.success("Class session cancelled", null);
    }
}
