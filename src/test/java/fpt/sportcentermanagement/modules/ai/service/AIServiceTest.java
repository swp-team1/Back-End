package fpt.sportcentermanagement.modules.ai.service;

import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.ai.config.AIProperties;
import fpt.sportcentermanagement.modules.ai.entity.AIConversation;
import fpt.sportcentermanagement.modules.ai.entity.AIMessage;
import fpt.sportcentermanagement.modules.ai.repository.AIConversationRepository;
import fpt.sportcentermanagement.modules.ai.repository.AIMessageRepository;
import fpt.sportcentermanagement.modules.ai.dto.AIChatRequest;
import fpt.sportcentermanagement.modules.training.repository.TrainingRecordRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.MemberProfileRepository;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AIServiceTest {

    @Test
    void chatPersistsUserAndAssistantMessagesInOwnedConversation() {
        AIProperties properties = configuredProperties();
        RestClient.Builder clientBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(clientBuilder).build();
        server.expect(requestTo("https://ai.test/v1/chat/completions"))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"content\":\"Start with a gentle warm-up.\"}}]}",
                        MediaType.APPLICATION_JSON
                ));

        AIConversationRepository conversationRepository = mock(AIConversationRepository.class);
        AIMessageRepository messageRepository = mock(AIMessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        MemberProfileRepository profileRepository = mock(MemberProfileRepository.class);
        TrainingRecordRepository recordRepository = mock(TrainingRecordRepository.class);
        User member = member();
        when(userRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(member));
        when(conversationRepository.save(any(AIConversation.class))).thenAnswer(invocation -> {
            AIConversation conversation = invocation.getArgument(0);
            conversation.setId(9L);
            conversation.setUpdatedAt(Instant.now());
            return conversation;
        });
        when(messageRepository.save(any(AIMessage.class))).thenAnswer(invocation -> {
            AIMessage message = invocation.getArgument(0);
            message.setId(11L);
            message.setCreatedAt(Instant.now());
            return message;
        });

        AIService service = new AIService(
                properties,
                conversationRepository,
                messageRepository,
                userRepository,
                profileRepository,
                recordRepository,
                clientBuilder
        );

        var response = service.chat(2L, new AIChatRequest(null, "What should I do today?"));

        assertThat(response.conversationId()).isEqualTo(9L);
        assertThat(response.reply()).isEqualTo("Start with a gentle warm-up.");
        verify(messageRepository, org.mockito.Mockito.times(2)).save(any(AIMessage.class));
        server.verify();
    }

    @Test
    void refusesAIRequestsWhenProviderKeyIsMissing() {
        AIProperties properties = configuredProperties();
        properties.setApiKey("");
        AIMessageRepository messageRepository = mock(AIMessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        when(userRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(member()));
        AIService service = new AIService(
                properties,
                mock(AIConversationRepository.class),
                messageRepository,
                userRepository,
                mock(MemberProfileRepository.class),
                mock(TrainingRecordRepository.class),
                RestClient.builder()
        );

        assertThatThrownBy(() -> service.chat(2L, new AIChatRequest(null, "Help me train")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not configured");

        verify(messageRepository, never()).save(any(AIMessage.class));
    }

    @Test
    void refusesAIRequestsWhenDisabled() {
        AIProperties properties = configuredProperties();
        properties.setEnabled(false);
        AIMessageRepository messageRepository = mock(AIMessageRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        when(userRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(member()));
        AIService service = new AIService(
                properties,
                mock(AIConversationRepository.class),
                messageRepository,
                userRepository,
                mock(MemberProfileRepository.class),
                mock(TrainingRecordRepository.class),
                RestClient.builder()
        );

        assertThatThrownBy(() -> service.chat(2L, new AIChatRequest(null, "Help me train")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("disabled");

        verify(messageRepository, never()).save(any(AIMessage.class));
    }

    private AIProperties configuredProperties() {
        AIProperties properties = new AIProperties();
        properties.setApiBaseUrl("https://ai.test/v1");
        properties.setApiKey("test-key");
        properties.setModel("test-model");
        return properties;
    }

    private User member() {
        User member = new User();
        member.setId(2L);
        member.setRole(UserRole.MEMBER);
        member.setFullName("Test member");
        return member;
    }

}
