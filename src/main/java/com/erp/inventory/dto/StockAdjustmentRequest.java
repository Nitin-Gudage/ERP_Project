package com.erp.inventory.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class StockAdjustmentRequest {

    @NotNull(message = "Product ID is required")
    private Long productId;

    @NotNull(message = "Warehouse ID is required")
    private Long warehouseId;

    @NotNull(message = "Adjustment quantity is required (positive to increase, negative to decrease)")
    @Digits(integer = 11, fraction = 4, message = "Quantity must have at most 4 decimal places")
    private BigDecimal quantity;

    @NotBlank(message = "Remarks / reason for stock adjustment is required")
    @Size(max = 500, message = "Remarks must not exceed 500 characters")
    private String remarks;
}
