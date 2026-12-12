package com.erp.stocktransaction.dto;

import com.erp.common.enums.StockReferenceType;
import com.erp.common.enums.StockTransactionType;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class StockTransactionResponse {
    private Long id;
    private String transactionNumber;
    private Long productId;
    private String productCode;
    private String productName;
    private String unitSymbol;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private StockTransactionType transactionType;
    private BigDecimal quantity;
    private BigDecimal previousStock;
    private BigDecimal updatedStock;
    private StockReferenceType referenceType;
    private Long referenceId;
    private String remarks;
    private String createdByUsername;
    private LocalDateTime createdAt;
}
