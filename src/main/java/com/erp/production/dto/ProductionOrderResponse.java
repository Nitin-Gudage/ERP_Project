package com.erp.production.dto;

import com.erp.common.enums.ProductionOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class ProductionOrderResponse {
    private Long id;
    private String productionOrderNumber;
    private Long finishedProductId;
    private String finishedProductCode;
    private String finishedProductName;
    private String finishedProductUnitSymbol;
    private Long bomId;
    private String bomCode;
    private Integer bomVersion;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private Long salesOrderId;
    private String soNumber;
    private BigDecimal plannedQuantity;
    private BigDecimal producedQuantity;
    private BigDecimal rejectedQuantity;
    private LocalDate productionDate;
    private LocalDate expectedCompletionDate;
    private ProductionOrderStatus status;
    private Boolean materialsIssued;
    private Boolean materialsReserved;
    private Boolean allMaterialsAvailable;
    private String productionLine;
    private String remarks;
    private String completionRemarks;
    private String rejectionReason;
    private String createdByUsername;
    private String approvedByUsername;
    private LocalDateTime approvedAt;
    private LocalDateTime startedAt;
    private String rejectedByUsername;
    private LocalDateTime rejectedAt;
    private LocalDateTime completedAt;
    private String completionApprovedByUsername;
    private LocalDateTime completionApprovedAt;
    private String qaStatus;
    private String qaInspectedByUsername;
    private LocalDateTime qaInspectedAt;
    private BigDecimal qaPassedQuantity;
    private BigDecimal qaFailedQuantity;
    private String qaRemarks;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<String> linkedPurchaseOrderNumbers;
    private List<String> linkedRequisitionNumbers;
    private List<ProductionMaterialResponse> materials;
    private List<StatusHistoryResponse> statusHistory;

    @Data
    @Builder
    public static class ProductionMaterialResponse {
        private Long id;
        private Long rawMaterialId;
        private String rawMaterialCode;
        private String rawMaterialName;
        private String unitSymbol;
        private BigDecimal plannedQuantity;
        private BigDecimal reservedQuantity;
        private BigDecimal wastagePercentage;
        private BigDecimal issuedQuantity;
        private BigDecimal actualConsumedQuantity;
        private BigDecimal returnedQuantity;
        private BigDecimal varianceQuantity;
        private BigDecimal availableInWarehouse;
        private BigDecimal shortageQuantity;
    }

    @Data
    @Builder
    public static class StatusHistoryResponse {
        private Long id;
        private ProductionOrderStatus fromStatus;
        private ProductionOrderStatus toStatus;
        private String remarks;
        private String changedByUsername;
        private LocalDateTime changedAt;
    }
}
