package com.erp.notification.repository;

import com.erp.notification.entity.Notification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @EntityGraph(attributePaths = {"createdBy"})
    List<Notification> findTop30ByRecipientIdOrderByCreatedAtDesc(Long recipientId);

    @EntityGraph(attributePaths = {"createdBy"})
    List<Notification> findTop30ByRecipientIdAndNotificationTypeInOrderByCreatedAtDesc(
            Long recipientId, Collection<String> notificationTypes);

    long countByRecipientIdAndIsReadFalse(Long recipientId);

    long countByRecipientIdAndIsReadFalseAndNotificationTypeIn(
            Long recipientId, Collection<String> notificationTypes);

    long countByRecipientIdAndActionStatus(Long recipientId, String actionStatus);

    long countByRecipientIdAndActionStatusAndNotificationTypeIn(
            Long recipientId, String actionStatus, Collection<String> notificationTypes);

    @Modifying
    @Query("UPDATE Notification n SET n.isRead = true WHERE n.recipient.id = :recipientId AND n.isRead = false")
    int markAllAsReadByRecipientId(@Param("recipientId") Long recipientId);

    @Modifying
    @Query("""
            UPDATE Notification n
            SET n.actionStatus = :newStatus, n.isRead = true
            WHERE n.referenceType = :refType AND n.referenceId = :refId AND n.actionStatus = 'PENDING'
            """)
    int resolvePendingByReference(
            @Param("refType") String refType,
            @Param("refId") Long refId,
            @Param("newStatus") String newStatus);
}
