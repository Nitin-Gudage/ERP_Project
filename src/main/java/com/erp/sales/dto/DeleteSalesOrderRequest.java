package com.erp.sales.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DeleteSalesOrderRequest {

    @NotBlank(message = "Reason for deletion request is required")
    @Size(max = 500, message = "Reason must not exceed 500 characters")
    private String reason;
}
