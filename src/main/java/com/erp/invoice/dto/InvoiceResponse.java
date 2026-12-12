package com.erp.invoice.dto;

import com.erp.common.enums.InvoicePaymentStatus;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class InvoiceResponse {
    private Long id;
    private String invoiceNumber;
    private Long salesOrderId;
    private String soNumber;
    private Long salesDeliveryId;
    private String deliveryNumber;
    private Long customerId;
    private String customerCode;
    private String customerName;
    private String customerAddress;
    private String customerTaxNumber;
    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private LocalDate invoiceDate;
    private BigDecimal subtotal;
    private BigDecimal discountAmount;
    private BigDecimal cgstAmount;
    private BigDecimal sgstAmount;
    private BigDecimal taxAmount;
    private BigDecimal grandTotal;
    private String status;
    private InvoicePaymentStatus paymentStatus;
    private String paymentTerms;
    private String remarks;
    private String generatedByUsername;
    private LocalDateTime createdAt;
    private List<InvoiceItemResponse> items;

    @Data
    @Builder
    public static class InvoiceItemResponse {
        private Long id;
        private Long productId;
        private String productCode;
        private String productName;
        private String hsnCode;
        private String unitSymbol;
        private BigDecimal quantity;
        private BigDecimal unitPrice;
        private BigDecimal taxableAmount;
        private BigDecimal taxPercentage;
        private BigDecimal taxAmount;
        private BigDecimal lineTotal;
    }
}
