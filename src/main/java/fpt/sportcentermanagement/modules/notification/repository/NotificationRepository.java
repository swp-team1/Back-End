package fpt.sportcentermanagement.modules.notification.repository;

import fpt.sportcentermanagement.modules.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    List<Notification> findByRecipientIdOrderByCreatedAtDesc(Long recipientId);

    List<Notification> findByRecipientIdAndIsReadFalseOrderByCreatedAtDesc(Long recipientId);

    Optional<Notification> findByIdAndRecipientId(Long id, Long recipientId);

    long countByRecipientIdAndIsReadFalse(Long recipientId);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            "update Notification notification set notification.isRead = true, notification.readAt = :readAt "
                    + "where notification.recipient.id = :recipientId and notification.isRead = false"
    )
    int markAllRead(@org.springframework.data.repository.query.Param("recipientId") Long recipientId,
                    @org.springframework.data.repository.query.Param("readAt") java.time.Instant readAt);
}
