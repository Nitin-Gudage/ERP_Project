package com.erp.requisition.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class ConvertPrToPoRequest {

    @NotNull(message = "Supplier ID is required")
    private Long supplierId;

    private LocalDate orderDate;

    private LocalDate expectedDeliveryDate;

    @Size(max = 1000)
    private String remarks;

    private Boolean submitImmediately;

    @Valid
    @NotEmpty(message = "At least one requisition item is required")
    private List<ConvertItemRequest> items;

    @Data
    public static class ConvertItemRequest {
        @NotNull(message = "Requisition item ID is required")
        private Long requisitionItemId;

        @NotNull(message = "Ordered quantity is required")
        @DecimalMin(value = "0.0001", message = "Ordered quantity must be positive")
        private BigDecimal orderedQuantity;

        @NotNull(message = "Unit price is required")
        @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
        private BigDecimal unitPrice;

        private BigDecimal taxPercentage;
    }
}
