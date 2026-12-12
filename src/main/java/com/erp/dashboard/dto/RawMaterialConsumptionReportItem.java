package com.erp.dashboard.dto;

import com.erp.common.enums.ProductionOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
public class RawMaterialConsumptionReportItem {
    private Long productionOrderId;
    private String productionOrderNumber;
    private LocalDate productionDate;
    private ProductionOrderStatus productionStatus;
    private String finishedProductName;
    private String warehouseName;
    private Long rawMaterialId;
    private String rawMaterialCode;
    private String rawMaterialName;
    private String unitSymbol;
    private BigDecimal plannedQuantity;
    private BigDecimal wastagePercentage;
    private BigDecimal issuedQuantity;
    private BigDecimal actualConsumedQuantity;
    private BigDecimal varianceQuantity;
}
