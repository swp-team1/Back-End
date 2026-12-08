package fpt.sportcentermanagement.modules.classmanagement.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassResponse;
import fpt.sportcentermanagement.modules.classmanagement.service.SportClassService;
import io.swagger.v3.oas.annotations.Operation;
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
@RequestMapping("/api/v1/sport-classes")
@Tag(name = "Sport classes", description = "Sport class template management")
public class SportClassController {

    private final SportClassService sportClassService;

    public SportClassController(SportClassService sportClassService) {
        this.sportClassService = sportClassService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List non-deleted sport classes")
    public ResponseEntity<ApiResponse<List<SportClassResponse>>> list(
            @RequestParam(required = false) Long disciplineId,
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(ApiResponse.success(sportClassService.list(disciplineId, activeOnly)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get sport class detail")
    public ResponseEntity<ApiResponse<SportClassResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(sportClassService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Create a sport class (MANAGER only)")
    public ResponseEntity<ApiResponse<SportClassResponse>> create(@Valid @RequestBody SportClassRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Sport class created", sportClassService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Update a sport class (MANAGER only)")
    public ResponseEntity<ApiResponse<SportClassResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody SportClassRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Sport class updated", sportClassService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Soft-delete a sport class (MANAGER only)")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        sportClassService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Sport class deleted", null));
    }
}
