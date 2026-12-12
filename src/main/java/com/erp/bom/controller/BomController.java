package com.erp.bom.controller;

import com.erp.bom.dto.BomCalculationResponse;
import com.erp.bom.dto.BomRequest;
import com.erp.bom.dto.BomResponse;
import com.erp.bom.service.BomService;
import com.erp.common.dto.ApiResponse;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.BomStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/v1/boms")
@RequiredArgsConstructor
@Tag(name = "Bill of Materials (BOM)", description = "BOM versioning, activation, and material requirement calculations")
public class BomController {

    private final BomService bomService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "List BOMs with pagination, filtering by product or status, and search")
    public ResponseEntity<ApiResponse<PageResponse<BomResponse>>> list(
            @RequestParam(required = false) Long finishedProductId,
            @RequestParam(required = false) String productFamily,
            @RequestParam(required = false) BomStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir) {
        return ResponseEntity.ok(ApiResponse.success(
                "BOMs retrieved successfully",
                bomService.getBoms(finishedProductId, productFamily, status, search, page, size, sortBy, sortDir)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "Get BOM details including all raw material items")
    public ResponseEntity<ApiResponse<BomResponse>> getById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("BOM retrieved successfully", bomService.getById(id)));
    }

    @GetMapping("/product/{finishedProductId}/active")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "Get the currently ACTIVE BOM for a finished product")
    public ResponseEntity<ApiResponse<BomResponse>> getActiveByProduct(@PathVariable Long finishedProductId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Active BOM retrieved successfully",
                bomService.getActiveBomForProduct(finishedProductId)));
    }

    @PostMapping
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Create a new BOM version (starts in DRAFT status, Production only)")
    public ResponseEntity<ApiResponse<BomResponse>> create(@Valid @RequestBody BomRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("BOM created successfully", bomService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('PRODUCTION')")
    @Operation(summary = "Update a BOM if not inactive and not yet used in production (Production only)")
    public ResponseEntity<ApiResponse<BomResponse>> update(
            @PathVariable Long id,
            @Valid @RequestBody BomRequest request) {
        return ResponseEntity.ok(ApiResponse.success("BOM updated successfully", bomService.update(id, request)));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Activate a BOM version (deactivates previous active version for the same finished product)")
    public ResponseEntity<ApiResponse<BomResponse>> activate(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("BOM activated successfully", bomService.activate(id)));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER')")
    @Operation(summary = "Deactivate a BOM version")
    public ResponseEntity<ApiResponse<BomResponse>> deactivate(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("BOM deactivated successfully", bomService.deactivate(id)));
    }

    @GetMapping("/{id}/calculate-requirements")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "Calculate required raw materials for a target production quantity")
    public ResponseEntity<ApiResponse<BomCalculationResponse>> calculateRequirements(
            @PathVariable Long id,
            @RequestParam BigDecimal quantity) {
        return ResponseEntity.ok(ApiResponse.success(
                "Material requirements calculated successfully",
                bomService.calculateRequirements(id, quantity)));
    }
}
