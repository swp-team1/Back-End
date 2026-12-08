package fpt.sportcentermanagement.modules.ai.controller;

import fpt.sportcentermanagement.common.response.ApiResponse;
import fpt.sportcentermanagement.modules.ai.dto.AIChatRequest;
import fpt.sportcentermanagement.modules.ai.dto.AIConversationResponse;
import fpt.sportcentermanagement.modules.ai.dto.AIMessageResponse;
import fpt.sportcentermanagement.modules.ai.dto.AIReplyResponse;
import fpt.sportcentermanagement.modules.ai.dto.WorkoutRecommendationRequest;
import fpt.sportcentermanagement.modules.ai.service.AIService;
import fpt.sportcentermanagement.security.UserPrincipal;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/ai")
@PreAuthorize("hasAnyRole('MEMBER', 'COACH')")
@Tag(name = "AI assistant", description = "Workout recommendations and member/coach chat")
public class AIController {

    private final AIService aiService;

    public AIController(AIService aiService) {
        this.aiService = aiService;
    }

    @PostMapping("/recommendations/workout")
    public ResponseEntity<ApiResponse<AIReplyResponse>> recommendWorkout(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody WorkoutRecommendationRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                aiService.recommendWorkout(principal.getId(), request.preferences())
        ));
    }

    @PostMapping("/chat")
    public ResponseEntity<ApiResponse<AIReplyResponse>> chat(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody AIChatRequest request) {
        return ResponseEntity.ok(ApiResponse.success(aiService.chat(principal.getId(), request)));
    }

    @GetMapping("/conversations")
    public ResponseEntity<ApiResponse<List<AIConversationResponse>>> listConversations(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(aiService.listConversations(principal.getId())));
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<ApiResponse<List<AIMessageResponse>>> listMessages(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long conversationId) {
        return ResponseEntity.ok(ApiResponse.success(
                aiService.listMessages(principal.getId(), conversationId)
        ));
    }
}
