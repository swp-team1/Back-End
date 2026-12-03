package fpt.sportcentermanagement.modules.classmanagement.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassScheduleRuleRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.ClassScheduleRuleResponse;
import fpt.sportcentermanagement.modules.classmanagement.service.ClassManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/class-schedule-rules")
@PreAuthorize("hasRole('CENTER_MANAGER')")
public class ClassScheduleRuleController {

    private final ClassManagementService classManagementService;

    public ClassScheduleRuleController(ClassManagementService classManagementService) {
        this.classManagementService = classManagementService;
    }

    @GetMapping
    public ApiResponse<List<ClassScheduleRuleResponse>> getScheduleRules(
            @RequestParam(required = false) Long sportClassId) {
        return ApiResponse.success(classManagementService.getScheduleRules(sportClassId));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ClassScheduleRuleResponse>> createScheduleRule(
            @Valid @RequestBody ClassScheduleRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created(classManagementService.createScheduleRule(request)));
    }

    @DeleteMapping("/{ruleId}")
    public ApiResponse<Void> deactivateScheduleRule(@PathVariable Long ruleId) {
        classManagementService.deactivateScheduleRule(ruleId);
        return ApiResponse.success("Schedule rule deactivated", null);
    }
}
