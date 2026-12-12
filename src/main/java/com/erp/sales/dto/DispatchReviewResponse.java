package com.erp.sales.dto;

import com.erp.common.enums.SalesOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Stage 5 Step 1: Manager/Admin Dispatch Approval Popup Payload.
 */
@Data
@Builder
public class DispatchReviewResponse {
    private Long salesOrderId;
    private String soNumber;
    private SalesOrderStatus status;
    private String customerCode;
    private String customerName;
    private String warehouseCode;
    private String warehouseName;
    private LocalDate orderDate;
    private LocalDate expectedDeliveryDate;
    private BigDecimal grandTotal;
    private boolean eligibleForDispatch;
    private List<String> blockingReasons;
    private List<LinkedProductionStatus> linkedProductions;
    private List<ItemDispatchReadiness> items;

    @Data
    @Builder
    public static class LinkedProductionStatus {
        private Long id;
        private String productionOrderNumber;
        private String productName;
        private String status;
        private BigDecimal plannedQuantity;
        private BigDecimal acceptedQuantity;
        private BigDecimal rejectedQuantity;
    }

    @Data
    @Builder
    public static class ItemDispatchReadiness {
        private Long salesOrderItemId;
        private Long productId;
        private String productCode;
        private String productName;
        private String unitSymbol;
        private BigDecimal orderedQuantity;
        private BigDecimal reservedQuantity;
        private BigDecimal availableStock;
        private BigDecimal physicalStock;
        private boolean ready;
    }
}
