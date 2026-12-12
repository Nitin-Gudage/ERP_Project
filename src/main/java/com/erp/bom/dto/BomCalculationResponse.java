package com.erp.bom.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class BomCalculationResponse {
    private Long bomId;
    private String bomCode;
    private Integer bomVersion;
    private Long finishedProductId;
    private String finishedProductName;
    private BigDecimal plannedProductionQuantity;
    private List<MaterialRequirementItem> requirements;

    @Data
    @Builder
    public static class MaterialRequirementItem {
        private Long rawMaterialId;
        private String rawMaterialCode;
        private String rawMaterialName;
        private Long unitId;
        private String unitSymbol;
        private BigDecimal requiredPerUnit;
        private BigDecimal wastagePercentage;
        private BigDecimal baseRequiredQuantity;
        private BigDecimal wastageQuantity;
        private BigDecimal totalRequiredQuantity;
    }
}
