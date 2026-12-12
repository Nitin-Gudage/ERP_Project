package com.erp.sales.dto;

import com.erp.common.enums.DispatchStatus;
import com.erp.common.enums.SalesOrderStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class SalesDeliveryResponse {
    private Long id;
    private String deliveryNumber;
    private String idempotencyKey;
    private Long salesOrderId;
    private String soNumber;
    private String customerName;
    private SalesOrderStatus salesOrderStatus;
    private DispatchStatus status;
    private Long invoiceId;
    private String invoiceNumber;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private LocalDate deliveryDate;
    private Integer packageCount;
    private String transporterName;
    private String trackingNumber;
    private String packingRemarks;
    private String remarks;
    private String authorizedByUsername;
    private LocalDateTime authorizedAt;
    private String packedByUsername;
    private LocalDateTime packedAt;
    private String deliveredByUsername;
    private LocalDateTime dispatchedAt;
    private LocalDateTime createdAt;
    private List<SalesDeliveryItemResponse> items;

    @Data
    @Builder
    public static class SalesDeliveryItemResponse {
        private Long id;
        private Long salesOrderItemId;
        private Long productId;
        private String productCode;
        private String productName;
        private String unitSymbol;
        private BigDecimal deliveredQuantity;
        private BigDecimal pickedQuantity;
        private Boolean packed;
    }
}
