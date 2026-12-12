package com.erp.invoice.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.InvoicePaymentStatus;
import com.erp.invoice.dto.InvoiceResponse;
import com.erp.invoice.service.InvoiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/invoices")
@RequiredArgsConstructor
@Tag(name = "Invoices", description = "Auto-generated dispatch tax invoices linked to Sales Orders & Deliveries")
public class InvoiceController {

    private final InvoiceService invoiceService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','WAREHOUSE')")
    @Operation(summary = "List invoices (scoped to own orders for Sales users)")
    public ResponseEntity<ApiResponse<PageResponse<InvoiceResponse>>> list(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Invoices retrieved successfully",
                invoiceService.listInvoices(search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','WAREHOUSE')")
    @Operation(summary = "Get full tax invoice details including line items and linked SO/Delivery numbers")
    public ResponseEntity<ApiResponse<InvoiceResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Invoice retrieved successfully", invoiceService.getById(id)));
    }

    @GetMapping("/sales-order/{salesOrderId}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','WAREHOUSE')")
    @Operation(summary = "List invoices generated for a specific sales order")
    public ResponseEntity<ApiResponse<List<InvoiceResponse>>> getBySalesOrder(@PathVariable Long salesOrderId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order invoices retrieved successfully",
                invoiceService.getBySalesOrderId(salesOrderId)));
    }

    @PatchMapping("/{id}/payment-status")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Update invoice payment status separately from dispatch generation")
    public ResponseEntity<ApiResponse<InvoiceResponse>> updatePaymentStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        InvoicePaymentStatus status = InvoicePaymentStatus.valueOf(body.getOrDefault("paymentStatus", "UNPAID").trim().toUpperCase());
        return ResponseEntity.ok(ApiResponse.success(
                "Invoice payment status updated successfully",
                invoiceService.updatePaymentStatus(id, status)));
    }
}
