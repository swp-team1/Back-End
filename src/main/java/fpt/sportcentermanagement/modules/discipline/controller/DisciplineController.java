package fpt.sportcentermanagement.modules.discipline.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.discipline.dto.DisciplineRequest;
import fpt.sportcentermanagement.modules.discipline.dto.DisciplineResponse;
import fpt.sportcentermanagement.modules.discipline.service.DisciplineService;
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
@RequestMapping("/api/v1/disciplines")
public class DisciplineController {

    private final DisciplineService disciplineService;

    public DisciplineController(DisciplineService disciplineService) {
        this.disciplineService = disciplineService;
    }

    @GetMapping
    public ApiResponse<List<DisciplineResponse>> getActiveDisciplines() {
        return ApiResponse.success(disciplineService.getActiveDisciplines());
    }

    @GetMapping("/manage")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<List<DisciplineResponse>> getAllDisciplines() {
        return ApiResponse.success(disciplineService.getAllDisciplines());
    }

    @PostMapping
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ResponseEntity<ApiResponse<DisciplineResponse>> create(
            @Valid @RequestBody DisciplineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created(disciplineService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<DisciplineResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody DisciplineRequest request) {
        return ApiResponse.success(disciplineService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('CENTER_MANAGER')")
    public ApiResponse<Void> deactivate(@PathVariable Long id) {
        disciplineService.deactivate(id);
        return ApiResponse.success("Discipline deactivated", null);
    }
}
