package com.erp.production.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.ProductionOrderStatus;
import com.erp.production.dto.*;
import com.erp.production.service.ProductionOrderService;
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

@RestController
@RequestMapping("/api/v1/production")
@RequiredArgsConstructor
@Tag(name = "Production", description = "Manufacturing production orders, BOM material issuance, consumption, and completion")
public class ProductionOrderController {

    private final ProductionOrderService productionOrderService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "List production orders with filtering, date range, search, and pagination")
    public ResponseEntity<ApiResponse<PageResponse<ProductionOrderResponse>>> list(
            @RequestParam(required = false) Long finishedProductId,
            @RequestParam(required = false) Long warehouseId,
            @RequestParam(required = false) ProductionOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Production orders retrieved successfully",
                productionOrderService.getProductionOrders(
                        finishedProductId, warehouseId, status, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "Get production order details, raw material availability, and status history")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Production order retrieved successfully",
                productionOrderService.getById(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Create a production order using the finished product's active BOM (Production only)")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> create(@Valid @RequestBody ProductionOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Production order created successfully", productionOrderService.create(request)));
    }

    @PostMapping("/{id}/plan")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Move a DRAFT production order to PLANNED (Production only)")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> plan(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Production order planned successfully", productionOrderService.plan(id)));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Approve a production order after verifying raw material availability")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> approve(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Production order approved successfully", productionOrderService.approve(id)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Reject a DRAFT or PLANNED production order with a mandatory reason")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectProductionRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Production order rejected", productionOrderService.reject(id, request)));
    }

    @GetMapping("/{id}/material-check")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "Stage 2 & 4: Get BOM raw material availability popup payload with shortages")
    public ResponseEntity<ApiResponse<MaterialAvailabilityResponse>> getMaterialCheck(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Raw material availability retrieved successfully",
                productionOrderService.getMaterialAvailability(id)));
    }

    @PostMapping("/{id}/reserve-materials")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Stage 2 Case A: Reserve all required raw materials without deducting physical stock (Production only)")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> reserveMaterials(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Raw materials reserved for production",
                productionOrderService.reserveMaterials(id)));
    }

    @PostMapping("/{id}/order-short-materials")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Auto-generate a Draft Purchase Order for short raw materials (Production only)")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> orderShortMaterials(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Draft purchase order created for missing raw materials",
                productionOrderService.orderShortMaterials(id)));
    }

    @PostMapping("/{id}/issue-materials")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Issue required raw materials from warehouse inventory (Production only)")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> issueMaterials(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Raw materials issued for production successfully",
                productionOrderService.issueMaterials(id)));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Start production (Production only)")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> start(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Production started successfully", productionOrderService.start(id)));
    }

    @PostMapping("/{id}/consumption")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Record actual raw material consumption during production (Production only)")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> recordConsumption(
            @PathVariable Long id,
            @Valid @RequestBody MaterialConsumptionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Actual material consumption recorded successfully",
                productionOrderService.recordActualConsumption(id, request)));
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Submit completed production quantities for Manager/Admin approval (Production only)")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> complete(
            @PathVariable Long id,
            @Valid @RequestBody CompleteProductionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Production completion submitted for Manager/Admin approval",
                productionOrderService.complete(id, request)));
    }

    @PostMapping("/{id}/qa-approve")
    @PreAuthorize("hasRole('QA')")
    @Operation(summary = "QA Team passes quality inspection — stores QA-passed finished goods into warehouse inventory")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> qaApprove(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) QaInspectionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "QA inspection passed — finished goods stored in warehouse inventory",
                productionOrderService.qaApprove(id, request)));
    }

    @PostMapping("/{id}/qa-reject")
    @PreAuthorize("hasRole('QA')")
    @Operation(summary = "QA Team fails quality inspection — returns batch to IN_PROGRESS for rework without adding stock")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> qaReject(
            @PathVariable Long id,
            @Valid @RequestBody QaInspectionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "QA inspection failed — production order returned for rework",
                productionOrderService.qaReject(id, request)));
    }

    @PostMapping("/{id}/approve-completion")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Approve production completion (Manager/Admin) — stores accepted finished goods in inventory and authorizes dispatch if linked SO is ready")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> approveCompletion(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Production completion approved, finished goods stored in inventory",
                productionOrderService.approveCompletion(id)));
    }

    @PostMapping("/{id}/reject-completion")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Reject production completion with reason — returns order to IN_PROGRESS for rework without adding stock")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> rejectCompletion(
            @PathVariable Long id,
            @Valid @RequestBody RejectProductionRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Production completion rejected and returned to IN_PROGRESS",
                productionOrderService.rejectCompletion(id, request)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Cancel an eligible production order before material issuance")
    public ResponseEntity<ApiResponse<ProductionOrderResponse>> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Production order cancelled successfully", productionOrderService.cancel(id)));
    }
}
