package com.erp.sales.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Data
public class SalesDeliveryRequest {

    private LocalDate deliveryDate;

    @Size(max = 100, message = "Idempotency key must not exceed 100 characters")
    private String idempotencyKey;

    @Size(max = 500, message = "Remarks must not exceed 500 characters")
    private String remarks;

    @NotEmpty(message = "At least one item must be delivered")
    @Valid
    private List<DeliverItemRequest> items;

    @Data
    public static class DeliverItemRequest {

        @NotNull(message = "Sales order item ID is required")
        private Long salesOrderItemId;

        @NotNull(message = "Delivered quantity is required")
        @DecimalMin(value = "0.0001", message = "Delivered quantity must be greater than zero")
        @Digits(integer = 11, fraction = 4, message = "Delivered quantity must have at most 4 decimal places")
        private BigDecimal deliveredQuantity;
    }
}
