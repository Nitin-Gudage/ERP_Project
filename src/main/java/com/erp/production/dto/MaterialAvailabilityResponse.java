package com.erp.production.dto;

import com.erp.common.enums.ProductionOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * Stage 2 & Stage 4 Step 1: Production Raw Material Availability Popup Payload.
 */
@Data
@Builder
public class MaterialAvailabilityResponse {
    private Long productionOrderId;
    private String productionOrderNumber;
    private Long salesOrderId;
    private String salesOrderNumber;
    private Long finishedProductId;
    private String finishedProductCode;
    private String finishedProductName;
    private String finishedProductUnit;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private ProductionOrderStatus status;
    private BigDecimal plannedQuantity;
    private boolean allMaterialsAvailable;
    private boolean materialsReserved;
    private boolean materialsIssued;
    private boolean canReserveAndStart;
    private boolean hasPendingRequisition;
    private String activeRequisitionNumber;
    private List<MaterialLine> materials;

    @Data
    @Builder
    public static class MaterialLine {
        private Long rawMaterialId;
        private String rawMaterialCode;
        private String rawMaterialName;
        private String unitSymbol;
        private BigDecimal bomQuantityPerUnit;
        private BigDecimal wastagePercentage;
        private BigDecimal totalRequiredQuantity;
        private BigDecimal alreadyReservedQuantity;
        private BigDecimal alreadyIssuedQuantity;
        private BigDecimal remainingRequiredQuantity;
        private BigDecimal physicalStock;
        private BigDecimal reservedStock;
        private BigDecimal availableStock;
        private BigDecimal shortageQuantity;
        private BigDecimal estimatedUnitCost;
        private String suggestedSupplierName;
    }
}
