package com.erp.bom.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class BomRequest {

    @NotNull(message = "Finished product ID is required")
    private Long finishedProductId;

    @Size(max = 60, message = "BOM code must not exceed 60 characters")
    private String bomCode;

    @Min(value = 1, message = "Version must be at least 1")
    private Integer version;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    @NotEmpty(message = "BOM must contain at least one raw material item")
    @Valid
    private List<BomItemRequest> items;
}
