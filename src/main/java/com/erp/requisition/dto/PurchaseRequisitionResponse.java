package com.erp.requisition.dto;

import com.erp.common.enums.PurchaseRequisitionStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class PurchaseRequisitionResponse {
    private Long id;
    private String prNumber;
    private Long productionOrderId;
    private String productionOrderNumber;
    private Long salesOrderId;
    private String salesOrderNumber;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private PurchaseRequisitionStatus status;
    private LocalDate requiredByDate;
    private BigDecimal estimatedTotal;
    private String remarks;
    private String requestedByUsername;
    private LocalDateTime requestedAt;
    private String reviewedByUsername;
    private LocalDateTime reviewedAt;
    private String reviewRemarks;
    private List<String> linkedPurchaseOrderNumbers;
    private List<SuggestedSupplierDto> availableSuppliers;
    private List<ItemResponse> items;
    private LocalDateTime createdAt;

    @Data
    @Builder
    public static class SuggestedSupplierDto {
        private Long id;
        private String supplierCode;
        private String name;
        private String phone;
    }

    @Data
    @Builder
    public static class ItemResponse {
        private Long id;
        private Long rawMaterialId;
        private String rawMaterialCode;
        private String rawMaterialName;
        private String unitSymbol;
        private BigDecimal requiredQuantity;
        private BigDecimal availableQuantity;
        private BigDecimal shortageQuantity;
        private BigDecimal approvedQuantity;
        private BigDecimal orderedQuantity;
        private BigDecimal remainingQuantity;
        private BigDecimal estimatedUnitPrice;
        private BigDecimal estimatedLineTotal;
        private Long suggestedSupplierId;
        private String suggestedSupplierName;
    }
}
