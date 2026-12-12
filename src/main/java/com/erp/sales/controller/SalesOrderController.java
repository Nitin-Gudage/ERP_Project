package com.erp.sales.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.SalesOrderStatus;
import com.erp.sales.dto.*;
import com.erp.sales.service.SalesOrderService;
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
import java.util.Map;

@RestController
@RequestMapping("/api/v1/sales")
@RequiredArgsConstructor
@Tag(name = "Sales", description = "Sales orders, stock reservations, product deliveries, and deletion approvals")
public class SalesOrderController {

    private final SalesOrderService salesOrderService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','WAREHOUSE')")
    @Operation(summary = "List sales orders with filtering, date range, search, and pagination")
    public ResponseEntity<ApiResponse<PageResponse<SalesOrderResponse>>> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) SalesOrderStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales orders retrieved successfully",
                salesOrderService.getSalesOrders(customerId, status, fromDate, toDate, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','WAREHOUSE')")
    @Operation(summary = "Get sales order details including items and approval metadata")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Sales order retrieved successfully", salesOrderService.getById(id)));
    }

    @PostMapping
    @PreAuthorize("hasRole('SALES')")
    @Operation(summary = "Create a new DRAFT sales order (Sales only)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> create(@Valid @RequestBody SalesOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Sales order created successfully", salesOrderService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SALES')")
    @Operation(summary = "Update a DRAFT sales order directly, or an approved order after Manager/Admin edit approval (Sales only)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody SalesOrderRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Sales order updated successfully", salesOrderService.update(id, request)));
    }

    @PostMapping("/{id}/request-edit")
    @PreAuthorize("hasRole('SALES')")
    @Operation(summary = "Request Manager/Admin approval to edit an approved/submitted sales order (Sales only)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> requestEdit(
            @PathVariable Long id,
            @Valid @RequestBody EditSalesOrderRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Edit approval request sent to Manager/Admin",
                salesOrderService.requestEdit(id, request)));
    }

    @PostMapping("/{id}/approve-edit")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Approve sales order edit request (Manager/Admin only) — unlocks editing")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> approveEdit(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order editing unlocked upon approval",
                salesOrderService.approveEdit(id)));
    }

    @PostMapping("/{id}/reject-edit")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Reject sales order edit request (Manager/Admin only)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> rejectEdit(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {
        String remarks = body != null ? body.get("remarks") : null;
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order edit request rejected",
                salesOrderService.rejectEdit(id, remarks)));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('SALES')")
    @Operation(summary = "Submit a DRAFT sales order for Manager/Admin approval (Sales only)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> confirm(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order submitted for Manager/Admin approval",
                salesOrderService.confirm(id)));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Approve sales order (Manager/Admin) — routes to READY_FOR_DISPATCH if in stock, or IN_PRODUCTION if short")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> approve(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order approved successfully",
                salesOrderService.approve(id)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Reject sales order (Manager/Admin) with mandatory message")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> reject(
            @PathVariable Long id,
            @Valid @RequestBody RejectSalesOrderRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order rejected",
                salesOrderService.reject(id, request)));
    }

    @GetMapping("/{id}/review")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','WAREHOUSE')")
    @Operation(summary = "Stage 1: Get Manager/Admin stock review popup payload for a sales order")
    public ResponseEntity<ApiResponse<SalesOrderReviewResponse>> getReview(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order stock review retrieved successfully",
                salesOrderService.getReviewDetails(id)));
    }

    @PostMapping("/{id}/approve-for-dispatch")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Stage 1 Action: Approve sales order directly for Warehouse dispatch (requires 100% stock available)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> approveForDispatch(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order approved and authorized for Warehouse dispatch",
                salesOrderService.approveForDispatch(id)));
    }

    @PostMapping("/{id}/approve-for-production")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Stage 1 Action: Approve sales order for Production on shortage quantities")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> approveForProduction(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order approved for Production on shortage quantities",
                salesOrderService.approveForProduction(id)));
    }

    @PostMapping("/{id}/request-modification")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Stage 1 Action: Request Sales Order modification and return to DRAFT")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> requestModification(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order returned for modification",
                salesOrderService.requestModification(id, body != null ? body.get("remarks") : null)));
    }

    @GetMapping("/{id}/dispatch-review")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE')")
    @Operation(summary = "Stage 5: Get Manager/Admin dispatch approval popup payload with readiness & blocking checks")
    public ResponseEntity<ApiResponse<DispatchReviewResponse>> getDispatchReview(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Dispatch readiness review retrieved successfully",
                salesOrderService.getDispatchReview(id)));
    }

    @PostMapping("/{id}/approve-dispatch")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Stage 5: Explicitly approve sales order for Warehouse dispatch and create AUTHORIZED dispatch order")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> approveDispatch(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order approved for Warehouse dispatch",
                salesOrderService.approveDispatch(id)));
    }

    @PostMapping("/{id}/reject-dispatch")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Stage 5: Reject dispatch approval with reason")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> rejectDispatch(
            @PathVariable Long id,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.success(
                "Dispatch approval rejected",
                salesOrderService.rejectDispatch(id, body != null ? body.get("reason") : null)));
    }

    @PostMapping("/{id}/deliver")
    @PreAuthorize("hasRole('WAREHOUSE')")
    @Operation(summary = "Dispatch approved sales order, reduce inventory atomically, and auto-generate Invoice (Warehouse only)")
    public ResponseEntity<ApiResponse<SalesDeliveryResponse>> deliver(
            @PathVariable Long id,
            @Valid @RequestBody SalesDeliveryRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Order dispatched, inventory updated, and invoice generated",
                salesOrderService.deliver(id, request)));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES')")
    @Operation(summary = "Cancel an eligible sales order (Sales users can only cancel DRAFT orders)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order cancelled and reservations released",
                salesOrderService.cancel(id)));
    }

    @PostMapping("/{id}/request-delete")
    @PreAuthorize("hasRole('SALES')")
    @Operation(summary = "Request deletion approval from Manager/Admin and notify approvers (Sales only)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> requestDelete(
            @PathVariable Long id,
            @Valid @RequestBody DeleteSalesOrderRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Deletion approval request sent to Manager/Admin",
                salesOrderService.requestDelete(id, request)));
    }

    @PostMapping("/{id}/approve-delete")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Approve sales order deletion (Manager/Admin only) — marks confirmed order DELETED for audit tracking and releases reserved stock")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> approveDelete(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order marked DELETED upon approval",
                salesOrderService.approveDelete(id)));
    }

    @PostMapping("/{id}/reject-delete")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Reject sales order deletion request (Manager/Admin only)")
    public ResponseEntity<ApiResponse<SalesOrderResponse>> rejectDelete(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body) {
        String remarks = body != null ? body.get("remarks") : null;
        return ResponseEntity.ok(ApiResponse.success(
                "Sales order deletion request rejected",
                salesOrderService.rejectDelete(id, remarks)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES')")
    @Operation(summary = "Delete a DRAFT order directly (no approval needed, excluded from reports), or delete confirmed order as Manager/Admin (tracked as DELETED)")
    public ResponseEntity<ApiResponse<Void>> deleteOrder(@PathVariable Long id) {
        salesOrderService.deleteOrder(id);
        return ResponseEntity.ok(ApiResponse.success("Sales order deleted successfully", null));
    }

    @GetMapping("/{id}/deliveries")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES','WAREHOUSE')")
    @Operation(summary = "List delivery records for a sales order")
    public ResponseEntity<ApiResponse<List<SalesDeliveryResponse>>> getDeliveries(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales deliveries retrieved successfully",
                salesOrderService.getDeliveriesBySalesOrder(id)));
    }
}
