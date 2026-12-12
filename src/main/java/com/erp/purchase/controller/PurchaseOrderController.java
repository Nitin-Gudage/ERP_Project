package com.erp.purchase.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.PurchaseOrderStatus;
import com.erp.purchase.dto.*;
import com.erp.purchase.service.PurchaseOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/purchases")
@RequiredArgsConstructor
@Tag(name = "Purchases", description = "Purchase order management and warehouse goods receiving")
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    @Operation(summary = "List purchase orders with filtering, date range, search, and pagination")
    public ResponseEntity<ApiResponse<PageResponse<PurchaseOrderResponse>>> list(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase orders retrieved successfully",
                purchaseOrderService.getPurchaseOrders(supplierId, status, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    @Operation(summary = "Get purchase order details including items")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase order retrieved successfully",
                purchaseOrderService.getById(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Create a new purchase order (Manager/Admin)")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> create(@Valid @RequestBody PurchaseOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Purchase order created successfully", purchaseOrderService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Update a DRAFT purchase order (Manager/Admin)")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody PurchaseOrderRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase order updated successfully",
                purchaseOrderService.update(id, request)));
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Submit a DRAFT purchase order for approval (Manager/Admin)")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> submit(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase order submitted for approval",
                purchaseOrderService.submit(id)));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Approve a purchase order (Manager/Admin)")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> approve(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase order approved successfully",
                purchaseOrderService.approve(id)));
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize("hasRole('WAREHOUSE')")
    @Operation(summary = "Receive purchased materials (GRN) into warehouse and update inventory atomically (Warehouse only)")
    public ResponseEntity<ApiResponse<GoodsReceiptResponse>> receive(
            @PathVariable Long id,
            @Valid @RequestBody GoodsReceiptRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Goods received and inventory updated successfully",
                purchaseOrderService.receiveGoods(id, request)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Cancel an unreceived purchase order")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase order cancelled successfully",
                purchaseOrderService.cancel(id)));
    }

    @GetMapping("/{id}/receipts")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    @Operation(summary = "List goods receipt records for a purchase order")
    public ResponseEntity<ApiResponse<List<GoodsReceiptResponse>>> getReceipts(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Goods receipts retrieved successfully",
                purchaseOrderService.getReceiptsByPurchaseOrder(id)));
    }
}
