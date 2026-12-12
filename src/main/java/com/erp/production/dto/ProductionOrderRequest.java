package com.erp.production.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class ProductionOrderRequest {

    @NotNull(message = "Finished product ID is required")
    private Long finishedProductId;

    @NotNull(message = "Warehouse ID is required")
    private Long warehouseId;

    @NotNull(message = "Planned quantity is required")
    @DecimalMin(value = "0.0001", message = "Planned quantity must be greater than zero")
    @Digits(integer = 11, fraction = 4, message = "Planned quantity must have at most 4 decimal places")
    private BigDecimal plannedQuantity;

    @NotNull(message = "Production date is required")
    private LocalDate productionDate;

    private LocalDate expectedCompletionDate;

    private Boolean planImmediately = false;

    @Size(max = 1000, message = "Remarks must not exceed 1000 characters")
    private String remarks;
}
