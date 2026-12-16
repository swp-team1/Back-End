package fpt.sportcentermanagement.modules.ai.service;

import fpt.sportcentermanagement.common.enums.AIConversationType;
import fpt.sportcentermanagement.common.enums.AIMessageSenderType;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.ai.config.AIProperties;
import fpt.sportcentermanagement.modules.ai.dto.AIConversationResponse;
import fpt.sportcentermanagement.modules.ai.dto.AIChatRequest;
import fpt.sportcentermanagement.modules.ai.dto.AIMessageResponse;
import fpt.sportcentermanagement.modules.ai.dto.AIReplyResponse;
import fpt.sportcentermanagement.modules.ai.entity.AIConversation;
import fpt.sportcentermanagement.modules.ai.entity.AIMessage;
import fpt.sportcentermanagement.modules.ai.repository.AIConversationRepository;
import fpt.sportcentermanagement.modules.ai.repository.AIMessageRepository;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import fpt.sportcentermanagement.modules.training.repository.TrainingRecordRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class AIService {

    private static final Logger log = LoggerFactory.getLogger(AIService.class);
    private static final int MAX_HISTORY_MESSAGES = 20;
    private static final String SAFETY_GUIDANCE = """
            You are a helpful sports-center workout assistant. Give practical, moderate exercise guidance.
            Do not diagnose injuries or diseases, prescribe treatment, or recommend dangerous or extreme activity.
            If the user mentions pain, injury, pregnancy, chronic illness, or concerning symptoms, advise them to
            consult a qualified healthcare professional or their coach before exercising. State assumptions and
            suggest stopping if exercise causes pain. Do not claim to replace a coach or healthcare professional.
            """;
    private static final String RECOMMENDATION_DISCLAIMER =
            "\n\nLưu ý: Đây chỉ là gợi ý tập luyện chung, không thay thế tư vấn y tế hoặc huấn luyện viên. "
                    + "Hãy dừng tập nếu thấy đau hoặc khó chịu.";

    private final AIProperties properties;
    private final RestClient restClient;
    private final AIConversationRepository conversationRepository;
    private final AIMessageRepository messageRepository;
    private final UserRepository userRepository;
    private final MemberProfileRepository memberProfileRepository;
    private final TrainingRecordRepository trainingRecordRepository;

    public AIService(
            AIProperties properties,
            AIConversationRepository conversationRepository,
            AIMessageRepository messageRepository,
            UserRepository userRepository,
            MemberProfileRepository memberProfileRepository,
            TrainingRecordRepository trainingRecordRepository,
            RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.memberProfileRepository = memberProfileRepository;
        this.trainingRecordRepository = trainingRecordRepository;
        this.restClient = restClientBuilder
                .baseUrl(properties.getApiBaseUrl())
                .build();
    }

    @Transactional
    public AIReplyResponse chat(Long memberId, AIChatRequest request) {
        var member = getMember(memberId);
        AIConversation conversation = request.conversationId() == null
                ? newConversation(member, AIConversationType.ASSISTANT, titleFrom(request.message()))
                : conversationRepository.findByIdAndMemberId(request.conversationId(), memberId)
                        .filter(existing -> existing.getType() == AIConversationType.ASSISTANT)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Assistant conversation",
                                request.conversationId()
                        ));

        List<Map<String, String>> prompt = new ArrayList<>();
        prompt.add(message("system", SAFETY_GUIDANCE));
        if (conversation.getId() != null) {
            List<AIMessage> history = messageRepository
                    .findByConversationIdOrderByCreatedAtAsc(conversation.getId());
            int start = Math.max(0, history.size() - MAX_HISTORY_MESSAGES);
            for (AIMessage previous : history.subList(start, history.size())) {
                prompt.add(message(toProviderRole(previous.getSenderType()), previous.getContent()));
            }
        }
        prompt.add(message("user", request.message().trim()));

        String reply = requestProvider(prompt);
        Instant repliedAt = Instant.now();
        conversation = conversationRepository.save(conversation);
        saveMessage(conversation, AIMessageSenderType.USER, request.message().trim());
        AIMessage assistantMessage = saveMessage(conversation, AIMessageSenderType.ASSISTANT, reply);
        return new AIReplyResponse(conversation.getId(), assistantMessage.getContent(), repliedAt);
    }

    @Transactional
    public AIReplyResponse recommendWorkout(Long memberId, String preferences) {
        User member = getMember(memberId);
        String memberContext = buildMemberContext(memberId);
        String userPrompt = "Create a safe, practical workout recommendation for this member.\n"
                + "Fitness profile and recent progress:\n" + memberContext
                + (preferences == null || preferences.isBlank()
                ? ""
                : "\nMember preferences:\n" + preferences.trim());
        String reply = requestProvider(List.of(
                message("system", SAFETY_GUIDANCE
                        + "\nProvide a balanced routine with warm-up, exercises, sets/repetitions, rest, "
                        + "and a cool-down. Adapt it to the supplied experience and progress. "
                        + "Do not infer medical conditions."),
                message("user", userPrompt)
        ));
        String safeReply = reply + RECOMMENDATION_DISCLAIMER;
        AIConversation conversation = conversationRepository.save(newConversation(
                member,
                AIConversationType.RECOMMENDATION,
                "Workout recommendation"
        ));
        saveMessage(conversation, AIMessageSenderType.USER, userPrompt);
        AIMessage assistantMessage = saveMessage(conversation, AIMessageSenderType.ASSISTANT, safeReply);
        return new AIReplyResponse(conversation.getId(), assistantMessage.getContent(), Instant.now());
    }

    @Transactional(readOnly = true)
    public List<AIConversationResponse> listConversations(Long memberId) {
        return conversationRepository.findByMemberIdOrderByUpdatedAtDesc(memberId).stream()
                .map(AIConversationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AIMessageResponse> listMessages(Long memberId, Long conversationId) {
        AIConversation conversation = conversationRepository.findByIdAndMemberId(conversationId, memberId)
                .orElseThrow(() -> new ResourceNotFoundException("AI conversation", conversationId));
        return messageRepository.findByConversationIdOrderByCreatedAtAsc(conversation.getId()).stream()
                .map(AIMessageResponse::from)
                .toList();
    }

    private String buildMemberContext(Long memberId) {
        StringBuilder context = new StringBuilder();
        memberProfileRepository.findByUserId(memberId).ifPresent(profile -> {
            appendContext(context, "Fitness goal", profile.getFitnessGoal());
            appendContext(context, "Experience level", profile.getExperienceLevel());
        });
        List<String> recentProgress = trainingRecordRepository.findByMemberIdOrderByUpdatedAtDesc(memberId).stream()
                .limit(5)
                .map(record -> firstNonBlank(record.getProgressNote(), record.getResult()))
                .filter(value -> value != null && !value.isBlank())
                .toList();
        if (!recentProgress.isEmpty()) {
            context.append("Recent training progress: ")
                    .append(String.join("; ", recentProgress))
                    .append('\n');
        }
        return context.isEmpty() ? "No fitness profile or training history has been recorded." : context.toString();
    }

    private String requestProvider(List<Map<String, String>> messages) {
        if (!properties.isEnabled()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI assistant is disabled");
        }
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI assistant is not configured");
        }
        if (properties.getModel() == null || properties.getModel().isBlank()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI model is not configured");
        }
        try {
            JsonNode response = restClient.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .body(Map.of(
                            "model", properties.getModel(),
                            "messages", messages,
                            "temperature", 0.4
                    ))
                    .retrieve()
                    .body(JsonNode.class);
            String content = response == null
                    ? ""
                    : response.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "AI provider returned an empty response");
            }
            return content.trim();
        } catch (RestClientException ex) {
            log.warn("AI provider request failed (model={}, baseUrl={}): {}",
                    properties.getModel(), properties.getApiBaseUrl(), ex.getMessage());
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "AI provider request failed");
        }
    }

    private AIConversation newConversation(
            User member,
            AIConversationType type,
            String title) {
        AIConversation conversation = new AIConversation();
        conversation.setMember(member);
        conversation.setType(type);
        conversation.setTitle(title);
        return conversation;
    }

    private AIMessage saveMessage(AIConversation conversation, AIMessageSenderType sender, String content) {
        AIMessage message = new AIMessage();
        message.setConversation(conversation);
        message.setSenderType(sender);
        message.setContent(content);
        return messageRepository.save(message);
    }

    private User getMember(Long userId) {
        return userRepository.findByIdAndDeletedAtIsNull(userId)
                .filter(user -> user.getRole() == UserRole.MEMBER || user.getRole() == UserRole.COACH)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    private Map<String, String> message(String role, String content) {
        return Map.of("role", role, "content", content);
    }

    private String toProviderRole(AIMessageSenderType sender) {
        return switch (sender) {
            case USER -> "user";
            case ASSISTANT -> "assistant";
            case SYSTEM -> "system";
        };
    }

    private String titleFrom(String message) {
        String title = message.trim().replaceAll("\\s+", " ");
        return title.length() <= 200 ? title : title.substring(0, 197) + "...";
    }

    private String firstNonBlank(String preferred, String fallback) {
        return preferred == null || preferred.isBlank() ? fallback : preferred;
    }

    private void appendContext(StringBuilder context, String label, String value) {
        if (value != null && !value.isBlank()) {
            context.append(label).append(": ").append(value).append('\n');
        }
    }
}
