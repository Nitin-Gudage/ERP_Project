package com.erp.sales.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.DispatchStatus;
import com.erp.sales.dto.PackDispatchRequest;
import com.erp.sales.dto.SalesDeliveryResponse;
import com.erp.sales.service.SalesOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/dispatches")
@RequiredArgsConstructor
@Tag(name = "Warehouse Dispatch", description = "Stage 5 & 6: Authorized dispatch orders, picking/packing, complete dispatch confirmation, and auto-invoicing")
public class DispatchController {

    private final SalesOrderService salesOrderService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE','SALES')")
    @Operation(summary = "List authorized, packed, and completed warehouse dispatch orders")
    public ResponseEntity<ApiResponse<PageResponse<SalesDeliveryResponse>>> list(
            @RequestParam(required = false) DispatchStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "Dispatch orders retrieved successfully",
                salesOrderService.listDispatches(status, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','WAREHOUSE','SALES')")
    @Operation(summary = "Get complete dispatch order picking & packing details")
    public ResponseEntity<ApiResponse<SalesDeliveryResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Dispatch order retrieved successfully",
                salesOrderService.getDispatchById(id)));
    }

    @PostMapping("/{id}/pack")
    @PreAuthorize("hasRole('WAREHOUSE')")
    @Operation(summary = "Stage 5 Step 3: Confirm customer payment & mark dispatch READY_TO_DISPATCH (Warehouse only)")
    public ResponseEntity<ApiResponse<SalesDeliveryResponse>> pack(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) PackDispatchRequest request) {
        return ResponseEntity.ok(ApiResponse.success(
                "Payment confirmed & dispatch marked ready",
                salesOrderService.packDispatch(id, request != null ? request : new PackDispatchRequest())));
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('WAREHOUSE')")
    @Operation(summary = "Stage 5 Step 4 & Stage 6: Record package/carrier details, confirm complete dispatch, and auto-generate Tax Invoice (Warehouse only)")
    public ResponseEntity<ApiResponse<SalesDeliveryResponse>> confirm(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body) {
        String remarks = body != null && body.get("remarks") != null ? String.valueOf(body.get("remarks")) : null;
        String paymentStatus = body != null && body.get("paymentStatus") != null ? String.valueOf(body.get("paymentStatus")) : null;
        String paymentMode = body != null && body.get("paymentMode") != null ? String.valueOf(body.get("paymentMode")) : null;
        String paymentReference = body != null && body.get("paymentReference") != null ? String.valueOf(body.get("paymentReference")) : null;
        Boolean paymentConfirmed = body != null && body.get("paymentConfirmed") != null
                ? Boolean.parseBoolean(String.valueOf(body.get("paymentConfirmed")))
                : null;
        Integer packageCount = null;
        if (body != null && body.get("packageCount") != null && !String.valueOf(body.get("packageCount")).isBlank()) {
            try {
                packageCount = Integer.parseInt(String.valueOf(body.get("packageCount")).trim());
            } catch (NumberFormatException ignored) {
                packageCount = 0;
            }
        }
        String transporterName = body != null && body.get("transporterName") != null ? String.valueOf(body.get("transporterName")) : null;
        String trackingNumber = body != null && body.get("trackingNumber") != null ? String.valueOf(body.get("trackingNumber")) : null;
        String packingRemarks = body != null && body.get("packingRemarks") != null ? String.valueOf(body.get("packingRemarks")) : null;

        return ResponseEntity.ok(ApiResponse.success(
                "Complete dispatch confirmed and tax invoice generated",
                salesOrderService.confirmDispatch(
                        id, remarks, paymentConfirmed, paymentStatus, paymentMode, paymentReference,
                        packageCount, transporterName, trackingNumber, packingRemarks)));
    }
}
