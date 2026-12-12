package com.erp.inventory.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.ProductType;
import com.erp.common.enums.StockTransactionType;
import com.erp.inventory.dto.*;
import com.erp.inventory.service.InventoryService;
import com.erp.stocktransaction.dto.StockTransactionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
@Tag(name = "Inventory", description = "Multi-warehouse stock levels, adjustments, transfers, and immutable transaction ledger")
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "List inventory across warehouses with filtering, search, and pagination")
    public ResponseEntity<ApiResponse<PageResponse<InventoryResponse>>> getInventory(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) ProductType productType,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Inventory retrieved successfully",
                inventoryService.getInventory(warehouseId, productId, productType, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/product/{productId}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "Get stock breakdown by warehouse for a specific product")
    public ResponseEntity<ApiResponse<List<InventoryResponse>>> getByProduct(@PathVariable Long productId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Product inventory retrieved successfully",
                inventoryService.getInventoryByProduct(productId)));
    }

    @GetMapping("/low-stock")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','WAREHOUSE')")
    @Operation(summary = "List active products whose total available stock is below minimum threshold")
    public ResponseEntity<ApiResponse<List<LowStockItemResponse>>> getLowStock(
            @RequestParam(required = false) ProductType productType,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(ApiResponse.success(
                "Low stock items retrieved successfully",
                inventoryService.getLowStockProducts(productType, search)));
    }

    @PostMapping("/adjustments")
    @PreAuthorize("hasRole('WAREHOUSE')")
    @Operation(summary = "Perform a stock adjustment (positive or negative) with audit ledger entry (Warehouse only)")
    public ResponseEntity<ApiResponse<InventoryResponse>> adjustStock(@Valid @RequestBody StockAdjustmentRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Stock adjusted successfully",
                inventoryService.adjustStock(request)));
    }

    @PostMapping("/transfers")
    @PreAuthorize("hasRole('WAREHOUSE')")
    @Operation(summary = "Transfer stock atomically between two warehouses (Warehouse only)")
    public ResponseEntity<ApiResponse<StockTransferResponse>> transferStock(@Valid @RequestBody StockTransferRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Stock transferred successfully",
                inventoryService.transferStock(request)));
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE','PRODUCTION')")
    @Operation(summary = "Query immutable stock transaction history with filters and date range")
    public ResponseEntity<ApiResponse<PageResponse<StockTransactionResponse>>> getTransactions(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) StockTransactionType transactionType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Stock transactions retrieved successfully",
                inventoryService.getTransactions(
                        productId, warehouseId, transactionType, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }
}
