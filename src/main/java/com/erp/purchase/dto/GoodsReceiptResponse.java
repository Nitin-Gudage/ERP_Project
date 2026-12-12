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
public class GoodsReceiptResponse {
    private Long id;
    private String receiptNumber;
    private String idempotencyKey;
    private Long purchaseOrderId;
    private String poNumber;
    private PurchaseOrderStatus purchaseOrderStatus;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private LocalDate receiptDate;
    private String supplierInvoiceRef;
    private String status;
    private String remarks;
    private String qualityRemarks;
    private String receivedByUsername;
    private LocalDateTime createdAt;
    private List<GoodsReceiptItemResponse> items;

    @Data
    @Builder
    public static class GoodsReceiptItemResponse {
        private Long id;
        private Long purchaseOrderItemId;
        private Long productId;
        private String productCode;
        private String productName;
        private String unitSymbol;
        private BigDecimal receivedQuantity;
        private BigDecimal acceptedQuantity;
        private BigDecimal rejectedQuantity;
        private BigDecimal damagedQuantity;
        private String batchNumber;
    }
}
