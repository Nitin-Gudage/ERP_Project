package com.erp.bom.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class BomItemRequest {

    @NotNull(message = "Raw material product ID is required")
    private Long rawMaterialId;

    @NotNull(message = "Required quantity is required")
    @DecimalMin(value = "0.0001", message = "Required quantity must be greater than zero")
    @Digits(integer = 11, fraction = 4, message = "Required quantity must have at most 4 decimal places")
    private BigDecimal requiredQuantity;

    @NotNull(message = "Unit ID is required")
    private Long unitId;

    @DecimalMin(value = "0.00", message = "Wastage percentage cannot be negative")
    @DecimalMax(value = "100.00", message = "Wastage percentage cannot exceed 100")
    @Digits(integer = 3, fraction = 2, message = "Wastage percentage must have at most 2 decimal places")
    private BigDecimal wastagePercentage = BigDecimal.ZERO;
}
