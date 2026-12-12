package com.erp.dashboard.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.*;
import com.erp.dashboard.dto.*;
import com.erp.dashboard.service.DashboardReportService;
import com.erp.inventory.dto.InventoryResponse;
import com.erp.inventory.dto.LowStockItemResponse;
import com.erp.production.dto.ProductionOrderResponse;
import com.erp.purchase.dto.PurchaseOrderResponse;
import com.erp.sales.dto.SalesOrderResponse;
import com.erp.stocktransaction.dto.StockTransactionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
@Tag(name = "Reports", description = "Operational and analytical ERP reports")
public class ReportController {

    private final DashboardReportService reportService;

    @GetMapping("/current-stock")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE','PRODUCTION','QA')")
    @Operation(summary = "Current stock report across warehouses")
    public ResponseEntity<ApiResponse<PageResponse<InventoryResponse>>> currentStock(
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) ProductType productType,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Current stock report retrieved",
                reportService.getCurrentStockReport(warehouseId, productId, productType, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/low-stock")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE','PRODUCTION')")
    @Operation(summary = "Low stock report for products below minimum stock level")
    public ResponseEntity<ApiResponse<List<LowStockItemResponse>>> lowStock(
            @RequestParam(required = false) ProductType productType,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(ApiResponse.success(
                "Low stock report retrieved",
                reportService.getLowStockReport(productType, search)));
    }

    @GetMapping("/purchases")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Purchase orders report with date range and supplier filter")
    public ResponseEntity<ApiResponse<PageResponse<PurchaseOrderResponse>>> purchases(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "orderDate") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase report retrieved",
                reportService.getPurchaseReport(supplierId, status, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/sales")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES')")
    @Operation(summary = "Sales orders report with date range and customer filter")
    public ResponseEntity<ApiResponse<PageResponse<SalesOrderResponse>>> sales(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) SalesOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "orderDate") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales report retrieved",
                reportService.getSalesReport(customerId, status, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/production")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA')")
    @Operation(summary = "Production report with date range, finished product, warehouse, and status filters")
    public ResponseEntity<ApiResponse<PageResponse<ProductionOrderResponse>>> production(
            @RequestParam(required = false) Long finishedProductId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) ProductionOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "productionDate") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Production report retrieved",
                reportService.getProductionReport(
                        finishedProductId, warehouseId, status, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/stock-transactions")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    @Operation(summary = "Stock transaction ledger report with date range and movement type filters")
    public ResponseEntity<ApiResponse<PageResponse<StockTransactionResponse>>> stockTransactions(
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
                "Stock transaction report retrieved",
                reportService.getStockTransactionReport(
                        productId, warehouseId, transactionType, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/raw-material-consumption")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION')")
    @Operation(summary = "Raw material planned vs issued vs actual consumption report")
    public ResponseEntity<ApiResponse<PageResponse<RawMaterialConsumptionReportItem>>> rawMaterialConsumption(
            @RequestParam(required = false) Long rawMaterialId,
            @RequestParam(required = false) Long productionOrderId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Raw material consumption report retrieved",
                reportService.getRawMaterialConsumptionReport(
                        rawMaterialId, productionOrderId, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/warehouse-inventory")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    @Operation(summary = "Warehouse-wise aggregated inventory quantity and valuation report")
    public ResponseEntity<ApiResponse<List<WarehouseInventoryReportItem>>> warehouseInventory(
            @RequestParam(required = false) Long warehouseId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Warehouse-wise inventory report retrieved",
                reportService.getWarehouseWiseInventoryReport(warehouseId)));
    }

    @GetMapping("/product-stock")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE','PRODUCTION')")
    @Operation(summary = "Product-wise aggregated stock across all warehouses")
    public ResponseEntity<ApiResponse<List<ProductStockReportItem>>> productStock(
            @RequestParam(required = false) ProductType productType,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(ApiResponse.success(
                "Product-wise stock report retrieved",
                reportService.getProductWiseStockReport(productType, search)));
    }
}
