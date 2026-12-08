package fpt.sportcentermanagement.modules.discipline.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.discipline.dto.DisciplineRequest;
import fpt.sportcentermanagement.modules.discipline.dto.DisciplineResponse;
import fpt.sportcentermanagement.modules.discipline.service.DisciplineService;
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
@RequestMapping("/api/v1/disciplines")
@Tag(name = "Disciplines", description = "Sports discipline catalog management")
public class DisciplineController {

    private final DisciplineService disciplineService;

    public DisciplineController(DisciplineService disciplineService) {
        this.disciplineService = disciplineService;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List non-deleted disciplines")
    public ResponseEntity<ApiResponse<List<DisciplineResponse>>> list(
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(ApiResponse.success(disciplineService.list(activeOnly)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get discipline detail")
    public ResponseEntity<ApiResponse<DisciplineResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(disciplineService.get(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Create a discipline (MANAGER only)")
    public ResponseEntity<ApiResponse<DisciplineResponse>> create(@Valid @RequestBody DisciplineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created("Discipline created", disciplineService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Update a discipline (MANAGER only)")
    public ResponseEntity<ApiResponse<DisciplineResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody DisciplineRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Discipline updated", disciplineService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('MANAGER')")
    @Operation(summary = "Soft-delete a discipline (MANAGER only)")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        disciplineService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Discipline deleted", null));
    }
}
