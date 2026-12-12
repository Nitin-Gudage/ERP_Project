package com.erp.bom.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class BomItemResponse {
    private Long id;
    private Long rawMaterialId;
    private String rawMaterialCode;
    private String rawMaterialName;
    private BigDecimal requiredQuantity;
    private Long unitId;
    private String unitName;
    private String unitSymbol;
    private BigDecimal wastagePercentage;
    private BigDecimal effectiveQuantityPerUnit;
}
