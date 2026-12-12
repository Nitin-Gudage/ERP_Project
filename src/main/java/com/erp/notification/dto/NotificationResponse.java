package com.erp.notification.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class NotificationResponse {
    private Long id;
    private String title;
    private String message;
    private String notificationType;
    private String referenceType;
    private Long referenceId;
    private String actionStatus;
    private Boolean isRead;
    private String createdByUsername;
    private LocalDateTime createdAt;

    @Data
    @Builder
    public static class NotificationFeedResponse {
        private long unreadCount;
        private long pendingApprovalCount;
        private List<NotificationResponse> notifications;
    }
}
