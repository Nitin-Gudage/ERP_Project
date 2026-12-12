package com.erp.inventory.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class StockTransferResponse {
    private Long productId;
    private String productCode;
    private String productName;
    private BigDecimal transferredQuantity;
    private InventoryResponse sourceInventory;
    private InventoryResponse destinationInventory;
    private String outTransactionNumber;
    private String inTransactionNumber;
}
