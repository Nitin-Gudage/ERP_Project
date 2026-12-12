package com.erp.sales.dto;

import com.erp.common.enums.SalesOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Stage 1 Step 2: Manager/Admin Stock Review Popup Payload.
 */
@Data
@Builder
public class SalesOrderReviewResponse {
    private Long salesOrderId;
    private String soNumber;
    private SalesOrderStatus status;
    private String customerCode;
    private String customerName;
    private String customerPhone;
    private String salespersonUsername;
    private LocalDate orderDate;
    private LocalDate expectedDeliveryDate;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private BigDecimal subtotal;
    private BigDecimal taxAmount;
    private BigDecimal grandTotal;
    private String remarks;

    /**
     * ALL_STOCK_AVAILABLE | PARTIAL_STOCK_AVAILABLE | ZERO_STOCK_AVAILABLE
     */
    private String stockCondition;
    private boolean canApproveDispatch;
    private boolean requiresProduction;
    private BigDecimal totalOrderedQuantity;
    private BigDecimal totalAvailableQuantity;
    private BigDecimal totalProductionRequired;

    private List<ItemReview> items;

    @Data
    @Builder
    public static class ItemReview {
        private Long salesOrderItemId;
        private Long productId;
        private String productCode;
        private String productName;
        private String unitSymbol;
        private BigDecimal orderedQuantity;
        private BigDecimal physicalStock;
        private BigDecimal reservedStock;
        private BigDecimal availableStock;
        private BigDecimal productionRequired;
        private BigDecimal unitPrice;
        private BigDecimal lineTotal;
    }
}
