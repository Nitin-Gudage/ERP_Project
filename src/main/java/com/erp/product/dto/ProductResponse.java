package com.erp.product.dto;

import com.erp.common.enums.ProductType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class ProductResponse {
    private Long id;
    private String productCode;
    private String name;
    private String productFamily;
    private String variantName;
    private String brand;
    private String specifications;
    private Integer warrantyMonths;
    private String hsnCode;
    private Long categoryId;
    private String categoryName;
    private Long unitId;
    private String unitName;
    private String unitSymbol;
    private String description;
    private BigDecimal sellingPrice;
    private BigDecimal costPrice;
    private BigDecimal minimumStock;
    private ProductType productType;
    private Boolean active;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
