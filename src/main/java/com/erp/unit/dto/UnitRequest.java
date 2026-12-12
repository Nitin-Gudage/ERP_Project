package com.erp.unit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UnitRequest {

    @NotBlank(message = "Unit name is required")
    @Size(max = 60, message = "Unit name must not exceed 60 characters")
    private String name;

    @NotBlank(message = "Unit symbol is required")
    @Size(max = 20, message = "Unit symbol must not exceed 20 characters")
    private String symbol;

    @Size(max = 255, message = "Description must not exceed 255 characters")
    private String description;

    private Boolean active;
}
