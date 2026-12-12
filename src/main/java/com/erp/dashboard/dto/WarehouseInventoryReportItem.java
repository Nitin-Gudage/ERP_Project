package com.erp.dashboard.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class WarehouseInventoryReportItem {
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private String location;
    private long distinctProductsCount;
    private BigDecimal totalQuantityOnHand;
    private BigDecimal totalReservedQuantity;
    private BigDecimal totalAvailableQuantity;
    private BigDecimal totalInventoryValue;
}
