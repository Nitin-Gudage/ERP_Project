package com.erp.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class SalesOrderRequest {

    @NotNull(message = "Customer ID is required")
    private Long customerId;

    @NotNull(message = "Fulfillment warehouse ID is required")
    private Long warehouseId;

    @NotNull(message = "Order date is required")
    private LocalDate orderDate;

    private LocalDate expectedDeliveryDate;

    @Size(max = 1000, message = "Remarks must not exceed 1000 characters")
    private String remarks;

    @NotEmpty(message = "Sales order must contain at least one item")
    @Valid
    private List<SalesOrderItemRequest> items;

    @Data
    public static class SalesOrderItemRequest {

        @NotNull(message = "Product ID is required")
        private Long productId;

        @NotNull(message = "Ordered quantity is required")
        @DecimalMin(value = "0.0001", message = "Ordered quantity must be greater than zero")
        @Digits(integer = 11, fraction = 4, message = "Ordered quantity must have at most 4 decimal places")
        private BigDecimal orderedQuantity;

        @NotNull(message = "Unit price is required")
        @DecimalMin(value = "0.00", message = "Unit price cannot be negative")
        @Digits(integer = 13, fraction = 2, message = "Unit price must have at most 2 decimal places")
        private BigDecimal unitPrice;

        @DecimalMin(value = "0.00", message = "Tax percentage cannot be negative")
        @DecimalMax(value = "100.00", message = "Tax percentage cannot exceed 100")
        @Digits(integer = 3, fraction = 2, message = "Tax percentage must have at most 2 decimal places")
        private BigDecimal taxPercentage = BigDecimal.ZERO;
    }
}
