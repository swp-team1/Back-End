package fpt.sportcentermanagement.modules.training.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.training.dto.CreateTrainingAssignmentRequest;
import fpt.sportcentermanagement.modules.training.dto.CreateTrainingRecordRequest;
import fpt.sportcentermanagement.modules.training.dto.TrainingAssignmentResponse;
import fpt.sportcentermanagement.modules.training.dto.TrainingMemberOptionResponse;
import fpt.sportcentermanagement.modules.training.dto.TrainingPlanRequest;
import fpt.sportcentermanagement.modules.training.dto.TrainingPlanResponse;
import fpt.sportcentermanagement.modules.training.dto.TrainingRecordResponse;
import fpt.sportcentermanagement.modules.training.dto.UpdateTrainingAssignmentStatusRequest;
import fpt.sportcentermanagement.modules.training.dto.UpdateTrainingPlanStatusRequest;
import fpt.sportcentermanagement.modules.training.service.TrainingService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/training")
@Tag(name = "Training", description = "Coach plans, member assignments, and progress records")
public class TrainingController {

    private final TrainingService trainingService;

    public TrainingController(TrainingService trainingService) {
        this.trainingService = trainingService;
    }

    @GetMapping("/members")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<List<TrainingMemberOptionResponse>>> listSelectableMembers(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long sportClassId) {
        return ResponseEntity.ok(ApiResponse.success(
                trainingService.listSelectableMembers(principal.getId(), sportClassId)
        ));
    }

    @PostMapping("/plans")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<TrainingPlanResponse>> createPlan(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody TrainingPlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Training plan created",
                trainingService.createPlan(principal.getId(), request)
        ));
    }

    @GetMapping("/plans/mine")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<List<TrainingPlanResponse>>> listCoachPlans(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(trainingService.listPlansForCoach(principal.getId())));
    }

    @GetMapping("/plans/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<List<TrainingPlanResponse>>> listMemberPlans(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(trainingService.listPlansForMember(principal.getId())));
    }

    @PutMapping("/plans/{planId}")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<TrainingPlanResponse>> updatePlan(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long planId,
            @Valid @RequestBody TrainingPlanRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Training plan updated",
                trainingService.updatePlan(principal.getId(), planId, request)
        ));
    }

    @PatchMapping("/plans/{planId}/status")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<TrainingPlanResponse>> updatePlanStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long planId,
            @Valid @RequestBody UpdateTrainingPlanStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Training plan status updated",
                trainingService.updatePlanStatus(principal.getId(), planId, request.status())
        ));
    }

    @DeleteMapping("/plans/{planId}")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<Void>> archivePlan(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long planId) {
        trainingService.archivePlan(principal.getId(), planId);
        return ResponseEntity.ok(ApiResponse.success("Training plan archived", null));
    }

    @PostMapping("/plans/{planId}/assignments")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<TrainingAssignmentResponse>> createAssignment(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long planId,
            @Valid @RequestBody CreateTrainingAssignmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Training assignment created",
                trainingService.createAssignment(principal.getId(), planId, request)
        ));
    }

    @GetMapping("/assignments/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<List<TrainingAssignmentResponse>>> listMemberAssignments(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(trainingService.listAssignmentsForMember(principal.getId())));
    }

    @PatchMapping("/assignments/{assignmentId}/status")
    @PreAuthorize("hasAnyRole('MEMBER', 'COACH')")
    public ResponseEntity<ApiResponse<TrainingAssignmentResponse>> updateAssignmentStatus(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long assignmentId,
            @Valid @RequestBody UpdateTrainingAssignmentStatusRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Training assignment progress updated",
                trainingService.updateAssignmentStatus(
                        principal.getId(),
                        principal.getRole(),
                        assignmentId,
                        request.status()
                )
        ));
    }

    @PostMapping("/plans/{planId}/records")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<TrainingRecordResponse>> createRecord(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long planId,
            @Valid @RequestBody CreateTrainingRecordRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(
                "Training record created",
                trainingService.createRecord(principal.getId(), planId, request)
        ));
    }

    @GetMapping("/records/me")
    @PreAuthorize("hasRole('MEMBER')")
    public ResponseEntity<ApiResponse<List<TrainingRecordResponse>>> listMemberRecords(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(trainingService.listRecordsForMember(principal.getId())));
    }

    @GetMapping("/records/coach")
    @PreAuthorize("hasRole('COACH')")
    public ResponseEntity<ApiResponse<List<TrainingRecordResponse>>> listCoachRecords(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(trainingService.listRecordsForCoach(principal.getId())));
    }
}
