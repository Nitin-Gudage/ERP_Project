package com.erp.dashboard.dto;

import com.erp.inventory.dto.LowStockItemResponse;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class DashboardSummaryResponse {
    private long totalProducts;
    private long totalCustomers;
    private long totalSuppliers;
    private long totalEmployees;
    private long totalWarehouses;
    private long totalRawMaterials;
    private long totalFinishedGoods;
    private BigDecimal totalInventoryValue;
    private int lowStockProductsCount;
    private long pendingPurchaseOrders;
    private long pendingSalesOrders;
    private long activeProductionOrders;
    private long completedProductionOrders;
    private List<LowStockItemResponse> lowStockProducts;

    // Executive KPI metrics & period trends
    private BigDecimal totalProductionUnits;
    private BigDecimal productionGrowthPercent;
    private long totalSalesOrders;
    private BigDecimal salesOrdersGrowthPercent;
    private BigDecimal totalRevenue;
    private BigDecimal revenueGrowthPercent;
    private BigDecimal totalRawMaterialStock;
    private BigDecimal rawMaterialStockChangePercent;

    // Charts
    private List<MonthlyMetricPoint> monthlyProductionVsSales;
    private BigDecimal productWiseTotalUnits;
    private List<ProductProductionShare> productWiseProduction;
    private long orderStatusTotalCount;
    private List<OrderStatusShare> orderStatusBreakdown;

    // Operational tables & activity stream
    private List<RecentSalesOrderItem> recentSalesOrders;
    private List<StockAlertItem> stockAlerts;
    private List<ProductionScheduleItem> productionSchedule;
    private List<RecentActivityItem> recentActivities;

    @Data
    @Builder
    public static class MonthlyMetricPoint {
        private String monthKey;
        private String label;
        private BigDecimal productionQty;
        private BigDecimal salesQty;
    }

    @Data
    @Builder
    public static class ProductProductionShare {
        private Long productId;
        private String productName;
        private BigDecimal quantity;
        private BigDecimal percentage;
    }

    @Data
    @Builder
    public static class OrderStatusShare {
        private String key;
        private String label;
        private long count;
        private BigDecimal percentage;
    }

    @Data
    @Builder
    public static class RecentSalesOrderItem {
        private Long id;
        private String soNumber;
        private String customerName;
        private String primaryProductName;
        private int itemCount;
        private BigDecimal totalQuantity;
        private String status;
        private String statusLabel;
        private LocalDate orderDate;
        private BigDecimal grandTotal;
    }

    @Data
    @Builder
    public static class StockAlertItem {
        private Long productId;
        private String productCode;
        private String materialName;
        private String productType;
        private String unitSymbol;
        private BigDecimal currentStock;
        private BigDecimal reorderLevel;
        private String status;
    }

    @Data
    @Builder
    public static class ProductionScheduleItem {
        private Long id;
        private String productionOrderNumber;
        private String productName;
        private String unitSymbol;
        private BigDecimal plannedQuantity;
        private BigDecimal completedQuantity;
        private int progressPercent;
        private String status;
        private String displayStatus;
        private LocalDate productionDate;
    }

    @Data
    @Builder
    public static class RecentActivityItem {
        private Long id;
        private LocalDateTime timestamp;
        private String module;
        private String action;
        private String documentNumber;
        private String description;
        private String tone;
    }
}
