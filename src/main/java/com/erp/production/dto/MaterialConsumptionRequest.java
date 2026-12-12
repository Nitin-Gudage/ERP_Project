package com.erp.production.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class MaterialConsumptionRequest {

    @NotEmpty(message = "At least one material consumption entry is required")
    @Valid
    private List<MaterialConsumptionItem> items;

    @Data
    public static class MaterialConsumptionItem {

        @NotNull(message = "Raw material ID is required")
        private Long rawMaterialId;

        @NotNull(message = "Actual consumed quantity is required")
        @DecimalMin(value = "0.0000", message = "Actual consumed quantity cannot be negative")
        @Digits(integer = 11, fraction = 4, message = "Quantity must have at most 4 decimal places")
        private BigDecimal actualConsumedQuantity;
    }
}
