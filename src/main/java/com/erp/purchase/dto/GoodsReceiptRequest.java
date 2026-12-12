package com.erp.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class GoodsReceiptRequest {

    @NotNull(message = "Receiving warehouse ID is required")
    private Long warehouseId;

    private LocalDate receiptDate;

    @Size(max = 100, message = "Idempotency key must not exceed 100 characters")
    private String idempotencyKey;

    @Size(max = 120, message = "Supplier invoice/challan ref must not exceed 120 characters")
    private String supplierInvoiceRef;

    @Size(max = 500, message = "Remarks must not exceed 500 characters")
    private String remarks;

    @Size(max = 500, message = "Quality remarks must not exceed 500 characters")
    private String qualityRemarks;

    @NotEmpty(message = "At least one item must be received")
    @Valid
    private List<ReceiveItemRequest> items;

    @Data
    public static class ReceiveItemRequest {

        @NotNull(message = "Purchase order item ID is required")
        private Long purchaseOrderItemId;

        @NotNull(message = "Received quantity is required")
        @DecimalMin(value = "0.0001", message = "Received quantity must be greater than zero")
        @Digits(integer = 11, fraction = 4, message = "Received quantity must have at most 4 decimal places")
        private BigDecimal receivedQuantity;

        @DecimalMin(value = "0.0000", message = "Accepted quantity cannot be negative")
        @Digits(integer = 11, fraction = 4, message = "Accepted quantity must have at most 4 decimal places")
        private BigDecimal acceptedQuantity;

        @DecimalMin(value = "0.0000", message = "Rejected quantity cannot be negative")
        @Digits(integer = 11, fraction = 4, message = "Rejected quantity must have at most 4 decimal places")
        private BigDecimal rejectedQuantity;

        @DecimalMin(value = "0.0000", message = "Damaged quantity cannot be negative")
        @Digits(integer = 11, fraction = 4, message = "Damaged quantity must have at most 4 decimal places")
        private BigDecimal damagedQuantity;

        @Size(max = 80, message = "Batch number must not exceed 80 characters")
        private String batchNumber;
    }
}
