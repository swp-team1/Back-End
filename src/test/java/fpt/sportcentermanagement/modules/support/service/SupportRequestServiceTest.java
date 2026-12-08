package fpt.sportcentermanagement.modules.support.service;

import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.support.dto.UpdateSupportRequestStatus;
import fpt.sportcentermanagement.modules.support.entity.SupportRequest;
import fpt.sportcentermanagement.modules.support.repository.SupportRequestRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SupportRequestServiceTest {

    private final SupportRequestRepository requestRepository = mock(SupportRequestRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final NotificationService notificationService = mock(NotificationService.class);
    private final SupportRequestService service = new SupportRequestService(
            requestRepository,
            userRepository,
            notificationService
    );

    @Test
    void resolvesInProgressRequestWithResolutionAndNotifiesMember() {
        User member = new User();
        member.setId(2L);
        User staff = new User();
        staff.setId(3L);
        SupportRequest request = new SupportRequest();
        request.setId(10L);
        request.setMember(member);
        request.setSubject("Membership help");
        request.setStatus(SupportRequestStatus.IN_PROGRESS);
        when(requestRepository.findById(10L)).thenReturn(Optional.of(request));
        when(userRepository.findByIdAndDeletedAtIsNull(3L)).thenReturn(Optional.of(staff));
        when(requestRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.updateStatus(
                10L,
                3L,
                new UpdateSupportRequestStatus(SupportRequestStatus.RESOLVED, "Updated the member account")
        );

        assertThat(result.status()).isEqualTo(SupportRequestStatus.RESOLVED);
        assertThat(result.resolution()).isEqualTo("Updated the member account");
        assertThat(result.handledById()).isEqualTo(3L);
        assertThat(result.assignedStaffId()).isEqualTo(3L);
        assertThat(result.category()).isEqualTo("GENERAL");
        assertThat(result.priority()).isEqualTo("MEDIUM");
        verify(notificationService).create(anyLong(), any(), any(), any());
    }

    @Test
    void enforcesLinearBr30Transitions() {
        SupportRequest openReq = new SupportRequest();
        openReq.setId(11L);
        openReq.setStatus(SupportRequestStatus.OPEN);
        when(requestRepository.findById(11L)).thenReturn(Optional.of(openReq));

        assertThatThrownBy(() -> service.updateStatus(
                11L, 3L, new UpdateSupportRequestStatus(SupportRequestStatus.CLOSED, null)
        )).isInstanceOf(fpt.sportcentermanagement.common.exception.BusinessException.class)
                .hasMessageContaining("OPEN -> CLOSED");

        openReq.setStatus(SupportRequestStatus.IN_PROGRESS);
        assertThatThrownBy(() -> service.updateStatus(
                11L, 3L, new UpdateSupportRequestStatus(SupportRequestStatus.OPEN, null)
        )).isInstanceOf(fpt.sportcentermanagement.common.exception.BusinessException.class)
                .hasMessageContaining("IN_PROGRESS -> OPEN");
    }

    @Test
    void requiresResolutionNoteBeforeResolving() {
        SupportRequest request = new SupportRequest();
        request.setId(10L);
        request.setStatus(SupportRequestStatus.IN_PROGRESS);
        when(requestRepository.findById(10L)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> service.updateStatus(
                10L,
                3L,
                new UpdateSupportRequestStatus(SupportRequestStatus.RESOLVED, " ")
        )).isInstanceOf(fpt.sportcentermanagement.common.exception.BusinessException.class)
                .hasMessageContaining("resolution note");
    }
}
