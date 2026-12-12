package com.erp.inventory.dto;

import com.erp.common.enums.ProductType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class InventoryResponse {
    private Long id;
    private Long productId;
    private String productCode;
    private String productName;
    private ProductType productType;
    private String categoryName;
    private String unitSymbol;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private BigDecimal quantityOnHand;
    private BigDecimal reservedQuantity;
    private BigDecimal availableQuantity;
    private BigDecimal minimumStock;
    private BigDecimal unitCostPrice;
    private BigDecimal stockValue;
    private LocalDateTime updatedAt;
}
