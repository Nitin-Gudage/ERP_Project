package com.erp.audit.service;

import com.erp.audit.dto.ApprovalHistoryResponse;
import com.erp.audit.dto.AuditLogResponse;
import com.erp.audit.entity.ApprovalHistory;
import com.erp.audit.entity.AuditLog;
import com.erp.audit.repository.ApprovalHistoryRepository;
import com.erp.audit.repository.AuditLogRepository;
import com.erp.common.dto.PageResponse;
import com.erp.common.utils.PaginationUtils;
import com.erp.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final ApprovalHistoryRepository approvalHistoryRepository;
    private final AuditLogRepository auditLogRepository;

    @Transactional
    public void recordApproval(
            String entityType,
            Long entityId,
            String documentNumber,
            String action,
            String fromStatus,
            String toStatus,
            String remarks,
            User actor) {
        ApprovalHistory entry = ApprovalHistory.builder()
                .entityType(entityType)
                .entityId(entityId)
                .documentNumber(documentNumber)
                .action(action)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .remarks(remarks)
                .actedBy(actor)
                .actedAt(LocalDateTime.now())
                .build();
        approvalHistoryRepository.save(entry);
        log(entityType, action, entityType, entityId, documentNumber,
                String.format("%s -> %s%s", fromStatus != null ? fromStatus : "-", toStatus != null ? toStatus : "-",
                        (remarks != null && !remarks.isBlank()) ? " | " + remarks : ""),
                actor);
    }

    @Transactional
    public void log(
            String module,
            String action,
            String entityType,
            Long entityId,
            String documentNumber,
            String details,
            User actor) {
        AuditLog logEntry = AuditLog.builder()
                .module(module)
                .action(action)
                .entityType(entityType)
                .entityId(entityId)
                .documentNumber(documentNumber)
                .details(details)
                .performedBy(actor)
                .performedByUsername(actor != null ? actor.getUsername() : "system")
                .performedAt(LocalDateTime.now())
                .build();
        auditLogRepository.save(logEntry);
    }

    /**
     * Persists authentication session events (LOGIN, LOGOUT, LOGIN_FAILED) in an independent
     * transaction so failed login attempts are still recorded even when login throws an exception.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logAuthEvent(
            String action,
            User actor,
            String attemptedUsername,
            String documentNumber,
            String details) {
        String username = actor != null
                ? actor.getUsername()
                : (attemptedUsername != null && !attemptedUsername.isBlank() ? attemptedUsername.trim() : "unknown");
        String safeDoc = documentNumber != null && documentNumber.length() > 60
                ? documentNumber.substring(0, 60)
                : documentNumber;
        String safeDetails = details != null && details.length() > 980
                ? details.substring(0, 980)
                : details;
        AuditLog logEntry = AuditLog.builder()
                .module("AUTH")
                .action(action)
                .entityType("USER_SESSION")
                .entityId(actor != null ? actor.getId() : null)
                .documentNumber(safeDoc)
                .details(safeDetails)
                .performedBy(actor)
                .performedByUsername(username.length() > 100 ? username.substring(0, 100) : username)
                .performedAt(LocalDateTime.now())
                .build();
        auditLogRepository.save(logEntry);
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> getAuditLogs(
            String module, String entityType, String action, LocalDateTime fromDate, LocalDateTime toDate,
            String search, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<AuditLogResponse> result = auditLogRepository.search(module, entityType, action, fromDate, toDate, search, pageable)
                .map(a -> AuditLogResponse.builder()
                        .id(a.getId())
                        .module(a.getModule())
                        .action(a.getAction())
                        .entityType(a.getEntityType())
                        .entityId(a.getEntityId())
                        .documentNumber(a.getDocumentNumber())
                        .details(a.getDetails())
                        .performedByUsername(a.getPerformedByUsername())
                        .performedAt(a.getPerformedAt())
                        .build());
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public PageResponse<ApprovalHistoryResponse> getApprovalHistory(
            String entityType, LocalDateTime fromDate, LocalDateTime toDate,
            String search, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<ApprovalHistoryResponse> result = approvalHistoryRepository.search(entityType, fromDate, toDate, search, pageable)
                .map(this::toApprovalResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public List<ApprovalHistoryResponse> getEntityApprovals(String entityType, Long entityId) {
        return approvalHistoryRepository.findByEntityTypeAndEntityIdOrderByActedAtDesc(entityType, entityId)
                .stream()
                .map(this::toApprovalResponse)
                .toList();
    }

    private ApprovalHistoryResponse toApprovalResponse(ApprovalHistory a) {
        return ApprovalHistoryResponse.builder()
                .id(a.getId())
                .entityType(a.getEntityType())
                .entityId(a.getEntityId())
                .documentNumber(a.getDocumentNumber())
                .action(a.getAction())
                .fromStatus(a.getFromStatus())
                .toStatus(a.getToStatus())
                .remarks(a.getRemarks())
                .actedByUsername(a.getActedBy().getUsername())
                .actedAt(a.getActedAt())
                .build();
    }
}
