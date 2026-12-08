package fpt.sportcentermanagement.modules.support.service;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.common.enums.SupportRequestStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.notification.service.NotificationService;
import fpt.sportcentermanagement.modules.support.dto.CreateSupportRequest;
import fpt.sportcentermanagement.modules.support.dto.SupportRequestResponse;
import fpt.sportcentermanagement.modules.support.dto.UpdateSupportRequestStatus;
import fpt.sportcentermanagement.modules.support.entity.SupportRequest;
import fpt.sportcentermanagement.modules.support.repository.SupportRequestRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class SupportRequestService {

    private final SupportRequestRepository supportRequestRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    public SupportRequestService(
            SupportRequestRepository supportRequestRepository,
            UserRepository userRepository,
            NotificationService notificationService) {
        this.supportRequestRepository = supportRequestRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public SupportRequestResponse createForMember(Long memberId, Long createdById, CreateSupportRequest request) {
        var member = userRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("User", memberId));
        if (member.getRole() != UserRole.MEMBER) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Support requests must belong to a member");
        }
        var createdBy = userRepository.findByIdAndDeletedAtIsNull(createdById)
                .orElseThrow(() -> new ResourceNotFoundException("User", createdById));
        SupportRequest supportRequest = new SupportRequest();
        supportRequest.setMember(member);
        supportRequest.setCreatedBy(createdBy);
        supportRequest.setSubject(request.subject().trim());
        supportRequest.setDescription(request.description().trim());
        supportRequest.setCategory(normalizeOrDefault(request.category(), "GENERAL"));
        supportRequest.setPriority(normalizeOrDefault(request.priority(), "MEDIUM"));
        supportRequest.setStatus(SupportRequestStatus.OPEN);
        supportRequest = supportRequestRepository.save(supportRequest);
        notificationService.create(
                memberId,
                NotificationType.SUPPORT_REQUEST_CREATED,
                "Support request received",
                "Your support request \"" + supportRequest.getSubject() + "\" has been received."
        );
        return SupportRequestResponse.from(supportRequest);
    }

    @Transactional(readOnly = true)
    public List<SupportRequestResponse> listForMember(Long memberId) {
        return supportRequestRepository.findByMemberIdOrderByCreatedAtDesc(memberId)
                .stream()
                .filter(request -> request.getDeletedAt() == null)
                .map(SupportRequestResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SupportRequestResponse> listForStaff(
            SupportRequestStatus status,
            String category,
            String priority) {
        List<SupportRequest> requests = status == null
                ? supportRequestRepository.findAll()
                : supportRequestRepository.findByStatusOrderByCreatedAtAsc(status);
        return requests.stream()
                .filter(request -> request.getDeletedAt() == null)
                .filter(request -> category == null || category.isBlank()
                        || normalizeOrDefault(request.getCategory(), "GENERAL")
                        .equalsIgnoreCase(category.trim()))
                .filter(request -> priority == null || priority.isBlank()
                        || normalizeOrDefault(request.getPriority(), "MEDIUM")
                        .equalsIgnoreCase(priority.trim()))
                .map(SupportRequestResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public SupportRequestResponse get(Long requestId, Long actorId, UserRole role) {
        SupportRequest request = supportRequestRepository.findById(requestId)
                .filter(item -> item.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Support request", requestId));
        if (!isStaff(role) && !request.getMember().getId().equals(actorId)) {
            throw new ResourceNotFoundException("Support request", requestId);
        }
        return SupportRequestResponse.from(request);
    }

    @Transactional
    public SupportRequestResponse assignStaff(Long requestId, Long staffId) {
        SupportRequest request = supportRequestRepository.findById(requestId)
                .filter(item -> item.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Support request", requestId));
        User staff = requireStaffUser(staffId);
        request.setHandledBy(staff);
        return SupportRequestResponse.from(supportRequestRepository.save(request));
    }

    @Transactional
    public SupportRequestResponse updateStatus(
            Long requestId,
            Long staffId,
            UpdateSupportRequestStatus update) {
        SupportRequest request = supportRequestRepository.findById(requestId)
                .filter(item -> item.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Support request", requestId));
        validateTransition(request.getStatus(), update.status(), update.resolution());
        Long targetStaffId = update.assignedStaffId() != null ? update.assignedStaffId() : staffId;
        User staff = requireStaffUser(targetStaffId);
        request.setStatus(update.status());
        request.setHandledBy(staff);
        if (update.status() == SupportRequestStatus.RESOLVED) {
            request.setResolution(update.resolution().trim());
        } else if (request.getStatus() == SupportRequestStatus.OPEN
                || request.getStatus() == SupportRequestStatus.IN_PROGRESS) {
            request.setResolution(null);
        }
        SupportRequest saved = supportRequestRepository.save(request);
        notificationService.create(
                request.getMember().getId(),
                NotificationType.SUPPORT_REQUEST_UPDATED,
                "Support request updated",
                "Your support request \"" + request.getSubject() + "\" is now " + request.getStatus() + "."
        );
        return SupportRequestResponse.from(saved);
    }

    /**
     * BR30 strict linear lifecycle: OPEN -> IN_PROGRESS -> RESOLVED -> CLOSED.
     */
    private void validateTransition(
            SupportRequestStatus current,
            SupportRequestStatus next,
            String resolution) {
        boolean allowed = switch (current) {
            case OPEN -> next == SupportRequestStatus.IN_PROGRESS;
            case IN_PROGRESS -> next == SupportRequestStatus.RESOLVED;
            case RESOLVED -> next == SupportRequestStatus.CLOSED;
            case CLOSED -> false;
        };
        if (!allowed) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "Invalid support request status transition: " + current + " -> " + next
            );
        }
        if (next == SupportRequestStatus.RESOLVED && (resolution == null || resolution.isBlank())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "A resolution note is required");
        }
    }

    private User requireStaffUser(Long staffId) {
        User staff = userRepository.findByIdAndDeletedAtIsNull(staffId)
                .orElseThrow(() -> new ResourceNotFoundException("User", staffId));
        if (staff.getRole() != null && !isStaff(staff.getRole())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "Assigned staff must be MANAGER or RECEPTIONIST");
        }
        return staff;
    }

    private boolean isStaff(UserRole role) {
        return role == UserRole.MANAGER || role == UserRole.RECEPTIONIST;
    }

    private String normalizeOrDefault(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
