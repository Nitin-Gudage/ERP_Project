package com.erp.audit.controller;

import com.erp.audit.dto.ApprovalHistoryResponse;
import com.erp.audit.dto.AuditLogResponse;
import com.erp.audit.service.AuditService;
import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
@Tag(name = "Audit & Approvals", description = "Complete ERP audit logs and approval decision history")
public class AuditController {

    private final AuditService auditService;

    @GetMapping("/logs")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "List persisted ERP audit logs")
    public ResponseEntity<ApiResponse<PageResponse<AuditLogResponse>>> listAuditLogs(
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Audit logs retrieved successfully",
                auditService.getAuditLogs(module, entityType, action, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/auth-history")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List user login and logout audit history (Admin only)")
    public ResponseEntity<ApiResponse<PageResponse<AuditLogResponse>>> listAuthHistory(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Login/logout history retrieved successfully",
                auditService.getAuditLogs("AUTH", "USER_SESSION", action, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/approvals")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "List approval & rejection history across all ERP modules")
    public ResponseEntity<ApiResponse<PageResponse<ApprovalHistoryResponse>>> listApprovals(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Approval history retrieved successfully",
                auditService.getApprovalHistory(entityType, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/approvals/{entityType}/{entityId}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "Get approval timeline for a specific ERP document")
    public ResponseEntity<ApiResponse<List<ApprovalHistoryResponse>>> getEntityApprovals(
            @PathVariable String entityType,
            @PathVariable Long entityId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Entity approval history retrieved successfully",
                auditService.getEntityApprovals(entityType, entityId)));
    }
}
