package com.erp.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class StockTransferRequest {

    @NotNull(message = "Product ID is required")
    private Long productId;

    @NotNull(message = "Source warehouse ID is required")
    private Long sourceWarehouseId;

    @NotNull(message = "Destination warehouse ID is required")
    private Long destinationWarehouseId;

    @NotNull(message = "Transfer quantity is required")
    @DecimalMin(value = "0.0001", message = "Transfer quantity must be greater than zero")
    @Digits(integer = 11, fraction = 4, message = "Quantity must have at most 4 decimal places")
    private BigDecimal quantity;

    @Size(max = 500, message = "Remarks must not exceed 500 characters")
    private String remarks;
}
