package com.erp.requisition.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.PurchaseRequisitionStatus;
import com.erp.purchase.dto.PurchaseOrderResponse;
import com.erp.requisition.dto.ConvertPrToPoRequest;
import com.erp.requisition.dto.PurchaseRequisitionResponse;
import com.erp.requisition.dto.RequisitionReviewRequest;
import com.erp.requisition.service.PurchaseRequisitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/requisitions")
@RequiredArgsConstructor
@Tag(name = "Purchase Requisitions", description = "Raw material shortage purchase requisitions, manager approval, and conversion to Purchase Orders")
public class PurchaseRequisitionController {

    private final PurchaseRequisitionService prService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','WAREHOUSE')")
    @Operation(summary = "List purchase requisitions with status/production filtering and pagination")
    public ResponseEntity<ApiResponse<PageResponse<PurchaseRequisitionResponse>>> list(
            @RequestParam(required = false) PurchaseRequisitionStatus status,
            @RequestParam(required = false) Long productionOrderId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase requisitions retrieved successfully",
                prService.list(status, productionOrderId, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','WAREHOUSE')")
    @Operation(summary = "Get purchase requisition details and review popup payload")
    public ResponseEntity<ApiResponse<PurchaseRequisitionResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase requisition retrieved successfully",
                prService.getById(id)));
    }

    @PostMapping("/production/{productionOrderId}")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Generate a Purchase Requisition for raw material shortages of a Production Order (Production only)")
    public ResponseEntity<ApiResponse<PurchaseRequisitionResponse>> createForProduction(
            @PathVariable Long productionOrderId,
            @RequestBody(required = false) Map<String, String> body) {
        String remarks = body != null ? body.get("remarks") : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Purchase requisition created and submitted for Manager/Admin approval",
                prService.createForProductionShortage(productionOrderId, remarks)));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Approve a Purchase Requisition (Manager/Admin only)")
    public ResponseEntity<ApiResponse<PurchaseRequisitionResponse>> approve(
            @PathVariable Long id,
            @RequestBody(required = false) RequisitionReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase requisition approved",
                prService.approve(id, request)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Reject a Purchase Requisition with mandatory reason (Manager/Admin only)")
    public ResponseEntity<ApiResponse<PurchaseRequisitionResponse>> reject(
            @PathVariable Long id,
            @Valid @RequestBody RequisitionReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase requisition rejected",
                prService.reject(id, request)));
    }

    @PostMapping("/{id}/request-modification")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Return a Purchase Requisition for modification (Manager/Admin only)")
    public ResponseEntity<ApiResponse<PurchaseRequisitionResponse>> requestModification(
            @PathVariable Long id,
            @Valid @RequestBody RequisitionReviewRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Purchase requisition returned for modification",
                prService.requestModification(id, request)));
    }

    @PostMapping("/{id}/convert-to-po")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Convert an APPROVED Purchase Requisition into a supplier Purchase Order (Manager/Admin)")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> convertToPo(
            @PathVariable Long id,
            @Valid @RequestBody ConvertPrToPoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Purchase order created from approved requisition",
                prService.convertToPurchaseOrder(id, request)));
    }
}
