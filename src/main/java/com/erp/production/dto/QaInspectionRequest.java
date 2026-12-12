package com.erp.production.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class QaInspectionRequest {

    @DecimalMin(value = "0.0000", message = "QA passed quantity cannot be negative")
    @Digits(integer = 11, fraction = 4, message = "QA passed quantity must have at most 4 decimal places")
    private BigDecimal passedQuantity;

    @DecimalMin(value = "0.0000", message = "QA failed quantity cannot be negative")
    @Digits(integer = 11, fraction = 4, message = "QA failed quantity must have at most 4 decimal places")
    private BigDecimal failedQuantity;

    @Size(max = 500, message = "QA remarks must not exceed 500 characters")
    private String remarks;
}
