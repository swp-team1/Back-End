package fpt.sportcentermanagement.modules.notification.dto;

import fpt.sportcentermanagement.common.enums.NotificationType;
import fpt.sportcentermanagement.modules.notification.entity.Notification;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String message,
        boolean read,
        Instant createdAt,
        Instant readAt
) {
    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                Boolean.TRUE.equals(notification.getIsRead()),
                notification.getCreatedAt(),
                notification.getReadAt()
        );
    }
}
