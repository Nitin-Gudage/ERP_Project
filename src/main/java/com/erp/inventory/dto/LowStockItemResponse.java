package com.erp.inventory.dto;

import com.erp.common.enums.ProductType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class LowStockItemResponse {
    private Long productId;
    private String productCode;
    private String productName;
    private ProductType productType;
    private String unitSymbol;
    private BigDecimal minimumStock;
    private BigDecimal totalQuantityOnHand;
    private BigDecimal totalReservedQuantity;
    private BigDecimal totalAvailableQuantity;
    private BigDecimal shortageQuantity;
}
