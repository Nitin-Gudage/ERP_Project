package com.erp.purchase.dto;

import com.erp.common.enums.PurchaseOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class PurchaseOrderResponse {
    private Long id;
    private String poNumber;
    private Long supplierId;
    private String supplierCode;
    private String supplierName;
    private Long productionOrderId;
    private String productionOrderNumber;
    private Long purchaseRequisitionId;
    private String purchaseRequisitionNumber;
    private Long salesOrderId;
    private String soNumber;
    private Long targetWarehouseId;
    private String targetWarehouseCode;
    private String targetWarehouseName;
    private LocalDate orderDate;
    private LocalDate expectedDeliveryDate;
    private PurchaseOrderStatus status;
    private BigDecimal subtotal;
    private BigDecimal taxAmount;
    private BigDecimal grandTotal;
    private String remarks;
    private String createdByUsername;
    private String approvedByUsername;
    private LocalDateTime approvedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<PurchaseOrderItemResponse> items;

    @Data
    @Builder
    public static class PurchaseOrderItemResponse {
        private Long id;
        private Long productId;
        private String productCode;
        private String productName;
        private String unitSymbol;
        private BigDecimal orderedQuantity;
        private BigDecimal receivedQuantity;
        private BigDecimal pendingQuantity;
        private BigDecimal unitPrice;
        private BigDecimal taxPercentage;
        private BigDecimal lineTotal;
    }
}
