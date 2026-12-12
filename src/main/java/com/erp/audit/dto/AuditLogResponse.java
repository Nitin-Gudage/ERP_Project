package com.erp.audit.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AuditLogResponse {
    private Long id;
    private String module;
    private String action;
    private String entityType;
    private Long entityId;
    private String documentNumber;
    private String details;
    private String performedByUsername;
    private LocalDateTime performedAt;
}
