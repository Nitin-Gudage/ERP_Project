package com.erp.production.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class CompleteProductionRequest {

    @DecimalMin(value = "0.0000", message = "Produced quantity cannot be negative")
    @Digits(integer = 11, fraction = 4, message = "Produced quantity must have at most 4 decimal places")
    private BigDecimal producedQuantity;

    @DecimalMin(value = "0.0000", message = "Accepted quantity cannot be negative")
    @Digits(integer = 11, fraction = 4, message = "Accepted quantity must have at most 4 decimal places")
    private BigDecimal acceptedQuantity;

    @DecimalMin(value = "0.0000", message = "Rejected quantity cannot be negative")
    @Digits(integer = 11, fraction = 4, message = "Rejected quantity must have at most 4 decimal places")
    private BigDecimal rejectedQuantity = BigDecimal.ZERO;

    @Size(max = 100, message = "Production line must not exceed 100 characters")
    private String productionLine;

    @Size(max = 500, message = "Remarks must not exceed 500 characters")
    private String remarks;

    @Valid
    private List<MaterialConsumptionRequest.MaterialConsumptionItem> actualMaterialConsumptions;
}
