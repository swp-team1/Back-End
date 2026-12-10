package fpt.sportcentermanagement.modules.classmanagement.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassScheduleRuleRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassScheduleRuleResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassSessionResponse;
import fpt.sportcentermanagement.modules.classmanagement.service.ClassScheduleRuleService;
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
@RequestMapping("/api/v1/class-schedule-rules")
@Tag(name = "Class schedule rules", description = "Recurring weekly schedule templates and session generation")
public class ClassScheduleRuleController {

    private final ClassScheduleRuleService ruleService;

    public ClassScheduleRuleController(ClassScheduleRuleService ruleService) {
        this.ruleService = ruleService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List active schedule rules")
    public ResponseEntity<ApiResponse<List<ClassScheduleRuleResponse>>> list(
            @RequestParam(required = false) Long sportClassId) {
        return ResponseEntity.ok(ApiResponse.success(ruleService.list(sportClassId)));
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Create a recurring weekly schedule rule (MANAGER only)")
    public ResponseEntity<ApiResponse<ClassScheduleRuleResponse>> create(
            @Valid @RequestBody ClassScheduleRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Schedule rule created", ruleService.create(request)));
    }

    @PostMapping("/{ruleId}/generate")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Generate concrete class sessions from a schedule rule (MANAGER only)")
    public ResponseEntity<ApiResponse<List<ClassSessionResponse>>> generate(
            @PathVariable Long ruleId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Class sessions generated", ruleService.generateSessions(ruleId, fromDate, toDate)));
    }

    @DeleteMapping("/{ruleId}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Soft-delete a schedule rule (MANAGER only)")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long ruleId) {
        ruleService.delete(ruleId, principal.getId());
        return ResponseEntity.ok(ApiResponse.success("Schedule rule deleted", null));
    }
}
