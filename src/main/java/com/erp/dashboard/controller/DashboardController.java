package com.erp.dashboard.controller;

import com.erp.common.dto.ApiResponse;
import com.erp.dashboard.dto.DashboardSummaryResponse;
import com.erp.dashboard.dto.SalesDashboardSummaryResponse;
import com.erp.dashboard.service.DashboardReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboard", description = "Executive ERP metrics and operational summary")
public class DashboardController {

    private final DashboardReportService dashboardReportService;

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','PRODUCTION','QA','WAREHOUSE')")
    @Operation(summary = "Retrieve complete ERP dashboard KPI summary and low stock alerts")
    public ResponseEntity<ApiResponse<DashboardSummaryResponse>> getSummary() {
        return ResponseEntity.ok(ApiResponse.success(
                "Dashboard summary retrieved successfully",
                dashboardReportService.getDashboardSummary()));
    }

    @GetMapping("/sales-summary")
    @PreAuthorize("hasAnyRole('ADMIN','MANAGER','SALES')")
    @Operation(summary = "Retrieve simplified sales-only dashboard summary for the logged-in user")
    public ResponseEntity<ApiResponse<SalesDashboardSummaryResponse>> getSalesSummary() {
        return ResponseEntity.ok(ApiResponse.success(
                "Sales dashboard summary retrieved successfully",
                dashboardReportService.getSalesUserDashboardSummary()));
    }
}
