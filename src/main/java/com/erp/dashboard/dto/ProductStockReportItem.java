package com.erp.dashboard.dto;

import com.erp.common.enums.ProductType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class ProductStockReportItem {
    private Long productId;
    private String productCode;
    private String productName;
    private ProductType productType;
    private String categoryName;
    private String unitSymbol;
    private BigDecimal unitCostPrice;
    private BigDecimal minimumStock;
    private BigDecimal totalQuantityOnHand;
    private BigDecimal totalReservedQuantity;
    private BigDecimal totalAvailableQuantity;
    private BigDecimal totalStockValue;
    private boolean lowStock;
}
