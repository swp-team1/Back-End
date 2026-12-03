package fpt.sportcentermanagement.modules.classmanagement.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassResponse;
import fpt.sportcentermanagement.modules.classmanagement.service.ClassManagementService;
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
@RequestMapping("/api/v1/classes")
public class SportClassController {

    private final ClassManagementService classManagementService;

    public SportClassController(ClassManagementService classManagementService) {
        this.classManagementService = classManagementService;
    }

    @GetMapping
    public ApiResponse<List<SportClassResponse>> getActiveClasses() {
        return ApiResponse.success(classManagementService.getActiveClasses());
    }

    @GetMapping("/manage")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<List<SportClassResponse>> getAllClasses() {
        return ApiResponse.success(classManagementService.getAllClasses());
    }

    @PostMapping
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ResponseEntity<ApiResponse<SportClassResponse>> createClass(
            @Valid @RequestBody SportClassRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created(classManagementService.createClass(request)));
    }

    @PutMapping("/{classId}")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<SportClassResponse> updateClass(
            @PathVariable Long classId,
            @Valid @RequestBody SportClassRequest request) {
        return ApiResponse.success(classManagementService.updateClass(classId, request));
    }

    @DeleteMapping("/{classId}")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<Void> deactivateClass(@PathVariable Long classId) {
        classManagementService.deactivateClass(classId);
        return ApiResponse.success("Class deactivated", null);
    }
}
