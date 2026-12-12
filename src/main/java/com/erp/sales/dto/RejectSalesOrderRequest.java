package com.erp.sales.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RejectSalesOrderRequest {

    @NotBlank(message = "Rejection message is required")
    @Size(max = 500, message = "Rejection message must not exceed 500 characters")
    private String reason;
}
