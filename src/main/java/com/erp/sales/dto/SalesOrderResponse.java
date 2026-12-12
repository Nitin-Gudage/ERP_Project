package com.erp.sales.dto;

import com.erp.common.enums.DeleteRequestStatus;
import com.erp.common.enums.SalesOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class SalesOrderResponse {
    private Long id;
    private String soNumber;
    private Long customerId;
    private String customerCode;
    private String customerName;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private LocalDate orderDate;
    private LocalDate expectedDeliveryDate;
    private SalesOrderStatus status;
    private BigDecimal subtotal;
    private BigDecimal taxAmount;
    private BigDecimal grandTotal;
    private String remarks;
    private Boolean deleteRequested;
    private DeleteRequestStatus deleteRequestStatus;
    private String deleteReason;
    private String deleteRequestedByUsername;
    private LocalDateTime deleteRequestedAt;
    private String deleteReviewedByUsername;
    private LocalDateTime deleteReviewedAt;
    private Boolean editRequested;
    private DeleteRequestStatus editRequestStatus;
    private String editReason;
    private String editRequestedByUsername;
    private LocalDateTime editRequestedAt;
    private String editReviewedByUsername;
    private LocalDateTime editReviewedAt;
    private String createdByUsername;
    private String confirmedByUsername;
    private LocalDateTime confirmedAt;
    private String approvedByUsername;
    private LocalDateTime approvedAt;
    private String rejectedByUsername;
    private LocalDateTime rejectedAt;
    private String rejectionReason;
    private Boolean dispatchApproved;
    private String dispatchApprovedByUsername;
    private LocalDateTime dispatchApprovedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<String> linkedProductionOrderNumbers;
    private List<String> linkedPurchaseOrderNumbers;
    private List<String> linkedInvoiceNumbers;
    private List<SalesOrderItemResponse> items;

    @Data
    @Builder
    public static class SalesOrderItemResponse {
        private Long id;
        private Long productId;
        private String productCode;
        private String productName;
        private String unitSymbol;
        private BigDecimal orderedQuantity;
        private BigDecimal deliveredQuantity;
        private BigDecimal pendingQuantity;
        private BigDecimal reservedQuantity;
        private BigDecimal unitPrice;
        private BigDecimal taxPercentage;
        private BigDecimal lineTotal;
    }
}
