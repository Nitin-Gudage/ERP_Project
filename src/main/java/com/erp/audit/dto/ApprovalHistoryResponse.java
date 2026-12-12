package com.erp.audit.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class ApprovalHistoryResponse {
    private Long id;
    private String entityType;
    private Long entityId;
    private String documentNumber;
    private String action;
    private String fromStatus;
    private String toStatus;
    private String remarks;
    private String actedByUsername;
    private LocalDateTime actedAt;
}
