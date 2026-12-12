package com.erp.product.dto;

import com.erp.common.enums.ProductType;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductRequest {

    @NotBlank(message = "Product code is required")
    @Size(max = 50, message = "Product code must not exceed 50 characters")
    private String productCode;

    @NotBlank(message = "Product name is required")
    @Size(max = 150, message = "Product name must not exceed 150 characters")
    private String name;

    @Size(max = 80, message = "Product family must not exceed 80 characters")
    private String productFamily;

    @Size(max = 100, message = "Variant name must not exceed 100 characters")
    private String variantName;

    @Size(max = 80, message = "Brand must not exceed 80 characters")
    private String brand;

    @Size(max = 500, message = "Specifications must not exceed 500 characters")
    private String specifications;

    @Min(value = 0, message = "Warranty months cannot be negative")
    @Max(value = 240, message = "Warranty months cannot exceed 240")
    private Integer warrantyMonths;

    @Size(max = 20, message = "HSN code must not exceed 20 characters")
    private String hsnCode;

    @NotNull(message = "Category ID is required")
    private Long categoryId;

    @NotNull(message = "Unit ID is required")
    private Long unitId;

    @Size(max = 1000, message = "Description must not exceed 1000 characters")
    private String description;

    @NotNull(message = "Selling price is required")
    @DecimalMin(value = "0.00", message = "Selling price cannot be negative")
    @Digits(integer = 13, fraction = 2, message = "Selling price must have at most 2 decimal places")
    private BigDecimal sellingPrice;

    @NotNull(message = "Cost price is required")
    @DecimalMin(value = "0.00", message = "Cost price cannot be negative")
    @Digits(integer = 13, fraction = 2, message = "Cost price must have at most 2 decimal places")
    private BigDecimal costPrice;

    @NotNull(message = "Minimum stock is required")
    @DecimalMin(value = "0.0000", message = "Minimum stock cannot be negative")
    @Digits(integer = 11, fraction = 4, message = "Minimum stock must have at most 4 decimal places")
    private BigDecimal minimumStock;

    @NotNull(message = "Product type is required")
    private ProductType productType;

    private Boolean active;
}
