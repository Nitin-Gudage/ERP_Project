package com.erp.notification.service;

import com.erp.common.enums.RoleName;
import com.erp.exception.ResourceNotFoundException;
import com.erp.notification.dto.NotificationResponse;
import com.erp.notification.entity.Notification;
import com.erp.notification.repository.NotificationRepository;
import com.erp.security.SecurityUtils;
import com.erp.user.entity.User;
import com.erp.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class NotificationService {

    /**
     * Strict role-to-notification relevance matrix.
     * Ensures every role only receives and views notifications actionable or directly relevant to that role.
     */
    private static final Map<RoleName, Set<String>> ROLE_ALLOWED_TYPES = buildRoleAllowedTypes();

    private static Map<RoleName, Set<String>> buildRoleAllowedTypes() {
        Map<RoleName, Set<String>> map = new EnumMap<>(RoleName.class);

        Set<String> managementTypes = Set.of(
                "SALES_ORDER_APPROVAL_REQUIRED",
                "SALES_EDIT_REQUEST",
                "SALES_DELETE_REQUEST",
                "DISPATCH_APPROVAL_REQUIRED",
                "PRODUCTION_APPROVAL_REQUIRED",
                "PRODUCTION_COMPLETION_APPROVAL_REQUIRED",
                "PURCHASE_REQUISITION_APPROVAL_REQUIRED",
                "PURCHASE_REQUISITION_APPROVED",
                "RAW_MATERIAL_SHORTAGE_PO",
                "BOM_MISSING_ALERT",
                "QA_FAILED",
                "INVOICE_GENERATED"
        );
        map.put(RoleName.ADMIN, managementTypes);
        map.put(RoleName.MANAGER, managementTypes);

        map.put(RoleName.SALES, Set.of(
                "SALES_ORDER_APPROVED",
                "SALES_ORDER_REJECTED",
                "SALES_ORDER_MODIFICATION_REQUESTED",
                "SALES_EDIT_APPROVED",
                "SALES_EDIT_REJECTED",
                "SALES_DELETE_APPROVED",
                "SALES_DELETE_REJECTED",
                "DISPATCH_REJECTED",
                "INVOICE_GENERATED"
        ));

        map.put(RoleName.PRODUCTION, Set.of(
                "PRODUCTION_APPROVED",
                "PRODUCTION_REJECTED",
                "RAW_MATERIAL_SHORTAGE",
                "RAW_MATERIALS_RECEIVED",
                "PRODUCTION_READY_TO_START",
                "PURCHASE_REQUISITION_REJECTED",
                "PURCHASE_REQUISITION_MODIFICATION",
                "QA_PASSED",
                "QA_FAILED",
                "PRODUCTION_COMPLETION_APPROVED",
                "PRODUCTION_COMPLETION_REJECTED",
                "BOM_MISSING_ALERT"
        ));

        map.put(RoleName.QA, Set.of(
                "QA_INSPECTION_REQUIRED"
        ));

        map.put(RoleName.WAREHOUSE, Set.of(
                "PURCHASE_ORDER_CREATED",
                "DISPATCH_AUTHORIZED",
                "WAREHOUSE_DISPATCH_READY",
                "QA_PASSED"
        ));

        return map;
    }

    /** Notification types where even the acting user's role has a direct follow-up step to perform. */
    private static final Set<String> ALLOW_SELF_NOTIFICATION_TYPES = Set.of(
            "DISPATCH_APPROVAL_REQUIRED",
            "PURCHASE_REQUISITION_APPROVED",
            "RAW_MATERIAL_SHORTAGE_PO"
    );

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public NotificationResponse.NotificationFeedResponse getMyNotifications() {
        Long userId = securityUtils.getCurrentUserId();
        Set<String> allowedTypes = resolveAllowedTypesForCurrentUser();
        if (allowedTypes.isEmpty()) {
            return NotificationResponse.NotificationFeedResponse.builder()
                    .unreadCount(0)
                    .pendingApprovalCount(0)
                    .notifications(List.of())
                    .build();
        }
        List<NotificationResponse> items = notificationRepository
                .findTop30ByRecipientIdAndNotificationTypeInOrderByCreatedAtDesc(userId, allowedTypes)
                .stream()
                .map(this::toResponse)
                .toList();
        return NotificationResponse.NotificationFeedResponse.builder()
                .unreadCount(notificationRepository.countByRecipientIdAndIsReadFalseAndNotificationTypeIn(userId, allowedTypes))
                .pendingApprovalCount(notificationRepository.countByRecipientIdAndActionStatusAndNotificationTypeIn(userId, "PENDING", allowedTypes))
                .notifications(items)
                .build();
    }

    private Set<String> resolveAllowedTypesForCurrentUser() {
        Set<String> allowed = new HashSet<>();
        for (GrantedAuthority auth : securityUtils.getCurrentUserDetails().getAuthorities()) {
            String authority = auth.getAuthority();
            if (authority != null && authority.startsWith("ROLE_")) {
                try {
                    RoleName roleName = RoleName.valueOf(authority.substring(5));
                    allowed.addAll(ROLE_ALLOWED_TYPES.getOrDefault(roleName, Set.of()));
                } catch (IllegalArgumentException ignored) {
                    // ignore unknown custom authority
                }
            }
        }
        return allowed;
    }

    @Transactional
    public void markAsRead(Long notificationId) {
        Long userId = securityUtils.getCurrentUserId();
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", notificationId));
        if (!notification.getRecipient().getId().equals(userId)) {
            throw new AccessDeniedException("Cannot access another user's notification");
        }
        notification.setIsRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void markAllAsRead() {
        notificationRepository.markAllAsReadByRecipientId(securityUtils.getCurrentUserId());
    }

    @Transactional
    public void notifyRoles(
            Collection<RoleName> roles,
            String title,
            String message,
            String notificationType,
            String referenceType,
            Long referenceId,
            String actionStatus,
            User actor) {
        List<RoleName> eligibleRoles = roles.stream()
                .filter(role -> ROLE_ALLOWED_TYPES.getOrDefault(role, Set.of()).contains(notificationType))
                .toList();
        if (eligibleRoles.isEmpty()) {
            return;
        }
        List<User> recipients = userRepository.findActiveUsersByRoleNames(eligibleRoles);
        boolean allowSelf = ALLOW_SELF_NOTIFICATION_TYPES.contains(notificationType);
        LocalDateTime now = LocalDateTime.now();
        for (User recipient : recipients) {
            if (!allowSelf && actor != null && recipient.getId().equals(actor.getId())) {
                continue;
            }
            notificationRepository.save(Notification.builder()
                    .recipient(recipient)
                    .title(title)
                    .message(message)
                    .notificationType(notificationType)
                    .referenceType(referenceType)
                    .referenceId(referenceId)
                    .actionStatus(actionStatus)
                    .isRead(false)
                    .createdBy(actor)
                    .createdAt(now)
                    .build());
        }
    }

    @Transactional
    public void notifyUser(
            User recipient,
            String title,
            String message,
            String notificationType,
            String referenceType,
            Long referenceId,
            String actionStatus,
            User actor) {
        if (recipient == null) return;
        notificationRepository.save(Notification.builder()
                .recipient(recipient)
                .title(title)
                .message(message)
                .notificationType(notificationType)
                .referenceType(referenceType)
                .referenceId(referenceId)
                .actionStatus(actionStatus)
                .isRead(false)
                .createdBy(actor)
                .createdAt(LocalDateTime.now())
                .build());
    }

    @Transactional
    public void resolvePendingNotifications(String referenceType, Long referenceId, String newActionStatus) {
        notificationRepository.resolvePendingByReference(referenceType, referenceId, newActionStatus);
    }

    private NotificationResponse toResponse(Notification n) {
        return NotificationResponse.builder()
                .id(n.getId())
                .title(n.getTitle())
                .message(n.getMessage())
                .notificationType(n.getNotificationType())
                .referenceType(n.getReferenceType())
                .referenceId(n.getReferenceId())
                .actionStatus(n.getActionStatus())
                .isRead(n.getIsRead())
                .createdByUsername(n.getCreatedBy() != null ? n.getCreatedBy().getUsername() : null)
                .createdAt(n.getCreatedAt())
                .build();
    }
}
