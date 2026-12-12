package com.erp.invoice.service;

import com.erp.audit.service.AuditService;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.InvoicePaymentStatus;
import com.erp.common.utils.DocumentNumberGenerator;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.invoice.dto.InvoiceResponse;
import com.erp.invoice.entity.Invoice;
import com.erp.invoice.entity.InvoiceItem;
import com.erp.invoice.repository.InvoiceRepository;
import com.erp.sales.entity.SalesDelivery;
import com.erp.sales.entity.SalesDeliveryItem;
import com.erp.sales.entity.SalesOrder;
import com.erp.sales.entity.SalesOrderItem;
import com.erp.security.SecurityUtils;
import com.erp.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InvoiceService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO = new BigDecimal("2");

    private final InvoiceRepository invoiceRepository;
    private final AuditService auditService;
    private final SecurityUtils securityUtils;

    @Transactional
    public Invoice generateForDelivery(SalesOrder so, SalesDelivery delivery, User actor) {
        return generateForDelivery(so, delivery, actor, InvoicePaymentStatus.UNPAID, null);
    }

    /**
     * Stage 6: Strictly idempotent automatic Tax Invoice generation upon final dispatch,
     * applying the payment status and reference verified during dispatch confirmation.
     */
    @Transactional
    public Invoice generateForDelivery(
            SalesOrder so,
            SalesDelivery delivery,
            User actor,
            InvoicePaymentStatus confirmedPaymentStatus,
            String paymentDetails) {
        Optional<Invoice> existing = invoiceRepository.findBySalesDeliveryId(delivery.getId());
        if (existing.isPresent()) {
            return existing.get();
        }

        InvoicePaymentStatus effectivePaymentStatus = confirmedPaymentStatus != null
                ? confirmedPaymentStatus
                : InvoicePaymentStatus.UNPAID;
        String paymentTerms = effectivePaymentStatus == InvoicePaymentStatus.PAID
                ? "Paid on Dispatch"
                : effectivePaymentStatus == InvoicePaymentStatus.PARTIALLY_PAID
                ? "Partial Payment on Dispatch"
                : "Net 30";
        String baseRemarks = "Auto-generated on dispatch " + delivery.getDeliveryNumber()
                + " for Sales Order " + so.getSoNumber();
        if (paymentDetails != null && !paymentDetails.isBlank()) {
            baseRemarks = baseRemarks + " | " + paymentDetails.trim();
        }

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;

        Invoice invoice = Invoice.builder()
                .invoiceNumber(DocumentNumberGenerator.generate("INV"))
                .salesOrder(so)
                .salesDelivery(delivery)
                .customer(so.getCustomer())
                .warehouse(delivery.getWarehouse())
                .invoiceDate(delivery.getDeliveryDate() != null ? delivery.getDeliveryDate() : LocalDate.now())
                .status("ISSUED")
                .paymentStatus(effectivePaymentStatus)
                .paymentTerms(paymentTerms)
                .discountAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .remarks(baseRemarks.length() > 1000 ? baseRemarks.substring(0, 1000) : baseRemarks)
                .generatedBy(actor)
                .build();

        for (SalesDeliveryItem sdItem : delivery.getItems()) {
            SalesOrderItem soItem = sdItem.getSalesOrderItem();
            BigDecimal qty = sdItem.getDeliveredQuantity().setScale(4, RoundingMode.HALF_UP);
            BigDecimal unitPrice = soItem.getUnitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal taxPct = soItem.getTaxPercentage().setScale(2, RoundingMode.HALF_UP);

            BigDecimal lineBase = qty.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTax = lineBase.multiply(taxPct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = lineBase.add(lineTax).setScale(2, RoundingMode.HALF_UP);

            subtotal = subtotal.add(lineBase);
            totalTax = totalTax.add(lineTax);

            invoice.addItem(InvoiceItem.builder()
                    .product(sdItem.getProduct())
                    .hsnCode(sdItem.getProduct().getHsnCode())
                    .quantity(qty)
                    .unitPrice(unitPrice)
                    .taxableAmount(lineBase)
                    .taxPercentage(taxPct)
                    .taxAmount(lineTax)
                    .lineTotal(lineTotal)
                    .build());
        }

        BigDecimal roundedSub = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal roundedTax = totalTax.setScale(2, RoundingMode.HALF_UP);
        BigDecimal cgst = roundedTax.divide(TWO, 2, RoundingMode.HALF_UP);
        BigDecimal sgst = roundedTax.subtract(cgst).setScale(2, RoundingMode.HALF_UP);

        invoice.setSubtotal(roundedSub);
        invoice.setTaxAmount(roundedTax);
        invoice.setCgstAmount(cgst);
        invoice.setSgstAmount(sgst);
        invoice.setGrandTotal(roundedSub.add(roundedTax).setScale(2, RoundingMode.HALF_UP));

        Invoice saved = invoiceRepository.saveAndFlush(invoice);
        auditService.log("INVOICE", "GENERATE_INVOICE", "INVOICE", saved.getId(), saved.getInvoiceNumber(),
                String.format("Auto-generated tax invoice for SO %s / Dispatch %s (Total: %s, Payment: %s%s)",
                        so.getSoNumber(), delivery.getDeliveryNumber(), saved.getGrandTotal(),
                        effectivePaymentStatus.name(),
                        (paymentDetails != null && !paymentDetails.isBlank()) ? " | " + paymentDetails.trim() : ""),
                actor);
        return saved;
    }

    @Transactional
    public InvoiceResponse updatePaymentStatus(Long id, InvoicePaymentStatus newStatus) {
        if (newStatus == null) {
            throw new BadRequestException("Payment status is required");
        }
        Invoice inv = invoiceRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", id));
        InvoicePaymentStatus prev = inv.getPaymentStatus();
        inv.setPaymentStatus(newStatus);
        if (newStatus == InvoicePaymentStatus.PAID) {
            inv.setStatus("PAID");
        } else if (newStatus == InvoicePaymentStatus.PARTIALLY_PAID) {
            inv.setStatus("PARTIALLY_PAID");
        } else if (newStatus == InvoicePaymentStatus.CANCELLED) {
            inv.setStatus("CANCELLED");
        } else {
            inv.setStatus("ISSUED");
        }
        invoiceRepository.save(inv);
        auditService.log("INVOICE", "UPDATE_PAYMENT_STATUS", "INVOICE", inv.getId(), inv.getInvoiceNumber(),
                String.format("Payment status updated: %s -> %s", prev, newStatus),
                securityUtils.getCurrentUser());
        return toResponse(inv, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceResponse> listInvoices(String search, int page, int size, String sortBy, String sortDir) {
        Long createdById = securityUtils.isSalesOnly() ? securityUtils.getCurrentUserId() : null;
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<InvoiceResponse> res = invoiceRepository.search(createdById, search, pageable)
                .map(inv -> toResponse(inv, false));
        return PageResponse.from(res);
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getById(Long id) {
        Invoice inv = invoiceRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", id));
        if (securityUtils.isSalesOnly() && !inv.getSalesOrder().getCreatedBy().getId().equals(securityUtils.getCurrentUserId())) {
            throw new AccessDeniedException("Sales users can only view invoices for their own sales orders");
        }
        return toResponse(inv, true);
    }

    @Transactional(readOnly = true)
    public List<InvoiceResponse> getBySalesOrderId(Long salesOrderId) {
        List<Invoice> invoices = invoiceRepository.findBySalesOrderIdOrderByCreatedAtDesc(salesOrderId);
        if (securityUtils.isSalesOnly() && !invoices.isEmpty()
                && !invoices.get(0).getSalesOrder().getCreatedBy().getId().equals(securityUtils.getCurrentUserId())) {
            throw new AccessDeniedException("Sales users can only view invoices for their own sales orders");
        }
        return invoices.stream().map(inv -> toResponse(inv, true)).toList();
    }

    public InvoiceResponse toResponse(Invoice inv, boolean includeItems) {
        List<InvoiceResponse.InvoiceItemResponse> itemResponses = includeItems
                ? inv.getItems().stream().map(i -> {
                    BigDecimal taxable = (i.getTaxableAmount() != null && i.getTaxableAmount().compareTo(BigDecimal.ZERO) > 0)
                            ? i.getTaxableAmount()
                            : i.getQuantity().multiply(i.getUnitPrice()).setScale(2, RoundingMode.HALF_UP);
                    BigDecimal taxAmt = (i.getTaxAmount() != null && i.getTaxAmount().compareTo(BigDecimal.ZERO) > 0)
                            ? i.getTaxAmount()
                            : i.getLineTotal().subtract(taxable).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
                    return InvoiceResponse.InvoiceItemResponse.builder()
                            .id(i.getId())
                            .productId(i.getProduct().getId())
                            .productCode(i.getProduct().getProductCode())
                            .productName(i.getProduct().getName())
                            .hsnCode(i.getHsnCode() != null ? i.getHsnCode() : i.getProduct().getHsnCode())
                            .unitSymbol(i.getProduct().getUnit().getSymbol())
                            .quantity(i.getQuantity())
                            .unitPrice(i.getUnitPrice())
                            .taxableAmount(taxable)
                            .taxPercentage(i.getTaxPercentage())
                            .taxAmount(taxAmt)
                            .lineTotal(i.getLineTotal())
                            .build();
                }).toList()
                : null;

        return InvoiceResponse.builder()
                .id(inv.getId())
                .invoiceNumber(inv.getInvoiceNumber())
                .salesOrderId(inv.getSalesOrder().getId())
                .soNumber(inv.getSalesOrder().getSoNumber())
                .salesDeliveryId(inv.getSalesDelivery().getId())
                .deliveryNumber(inv.getSalesDelivery().getDeliveryNumber())
                .customerId(inv.getCustomer().getId())
                .customerCode(inv.getCustomer().getCustomerCode())
                .customerName(inv.getCustomer().getName())
                .customerAddress(inv.getCustomer().getAddress())
                .customerTaxNumber(inv.getCustomer().getGstNumber())
                .warehouseId(inv.getWarehouse().getId())
                .warehouseCode(inv.getWarehouse().getWarehouseCode())
                .warehouseName(inv.getWarehouse().getName())
                .invoiceDate(inv.getInvoiceDate())
                .subtotal(inv.getSubtotal())
                .discountAmount(inv.getDiscountAmount())
                .cgstAmount(inv.getCgstAmount())
                .sgstAmount(inv.getSgstAmount())
                .taxAmount(inv.getTaxAmount())
                .grandTotal(inv.getGrandTotal())
                .status(inv.getStatus())
                .paymentStatus(inv.getPaymentStatus())
                .paymentTerms(inv.getPaymentTerms())
                .remarks(inv.getRemarks())
                .generatedByUsername(inv.getGeneratedBy().getUsername())
                .createdAt(inv.getCreatedAt())
                .items(itemResponses)
                .build();
    }
}
