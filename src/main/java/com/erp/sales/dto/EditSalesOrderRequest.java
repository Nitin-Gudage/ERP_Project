package com.erp.sales.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class EditSalesOrderRequest {

    @NotBlank(message = "Reason for editing the approved order is required")
    @Size(max = 500, message = "Edit reason must not exceed 500 characters")
    private String reason;
}
