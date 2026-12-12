package com.erp.dashboard.service;

import com.erp.audit.entity.AuditLog;
import com.erp.audit.repository.AuditLogRepository;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.*;
import com.erp.common.utils.PaginationUtils;
import com.erp.customer.repository.CustomerRepository;
import com.erp.dashboard.dto.*;
import com.erp.user.repository.UserRepository;
import com.erp.inventory.dto.InventoryResponse;
import com.erp.inventory.dto.LowStockItemResponse;
import com.erp.inventory.repository.InventoryRepository;
import com.erp.inventory.service.InventoryService;
import com.erp.product.repository.ProductRepository;
import com.erp.production.dto.ProductionOrderResponse;
import com.erp.production.entity.ProductionMaterial;
import com.erp.production.entity.ProductionOrder;
import com.erp.production.repository.ProductionMaterialRepository;
import com.erp.production.repository.ProductionOrderRepository;
import com.erp.production.service.ProductionOrderService;
import com.erp.purchase.dto.PurchaseOrderResponse;
import com.erp.purchase.repository.PurchaseOrderRepository;
import com.erp.purchase.service.PurchaseOrderService;
import com.erp.sales.dto.SalesOrderResponse;
import com.erp.sales.entity.SalesOrder;
import com.erp.sales.entity.SalesOrderItem;
import com.erp.sales.repository.SalesOrderRepository;
import com.erp.sales.service.SalesOrderService;
import com.erp.security.SecurityUtils;
import com.erp.stocktransaction.dto.StockTransactionResponse;
import com.erp.stocktransaction.entity.StockTransaction;
import com.erp.stocktransaction.repository.StockTransactionRepository;
import com.erp.supplier.repository.SupplierRepository;
import com.erp.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardReportService {

    private static final List<ProductionOrderStatus> EXCLUDED_PRODUCTION_STATUSES = List.of(
            ProductionOrderStatus.CANCELLED,
            ProductionOrderStatus.REJECTED);

    private static final List<SalesOrderStatus> EXCLUDED_SALES_STATUSES = List.of(
            SalesOrderStatus.CANCELLED,
            SalesOrderStatus.REJECTED,
            SalesOrderStatus.DELETED);

    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final SupplierRepository supplierRepository;
    private final UserRepository userRepository;
    private final WarehouseRepository warehouseRepository;
    private final InventoryRepository inventoryRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final ProductionOrderRepository productionOrderRepository;
    private final ProductionMaterialRepository productionMaterialRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final AuditLogRepository auditLogRepository;
    private final InventoryService inventoryService;
    private final PurchaseOrderService purchaseOrderService;
    private final SalesOrderService salesOrderService;
    private final ProductionOrderService productionOrderService;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public SalesDashboardSummaryResponse getSalesUserDashboardSummary() {
        Long currentUserId = securityUtils.getCurrentUserId();
        PageResponse<SalesOrderResponse> recentPage = salesOrderService.getSalesOrdersByCreator(
                null, currentUserId, null, null, null, null, 0, 8, "createdAt", "desc");

        return SalesDashboardSummaryResponse.builder()
                .totalMyOrders(salesOrderRepository.countByCreatedById(currentUserId))
                .draftOrders(salesOrderRepository.countByCreatedByIdAndStatus(currentUserId, SalesOrderStatus.DRAFT))
                .confirmedOrders(salesOrderRepository.countByCreatedByIdAndStatus(currentUserId, SalesOrderStatus.CONFIRMED))
                .partiallyDeliveredOrders(salesOrderRepository.countByCreatedByIdAndStatus(currentUserId, SalesOrderStatus.PARTIALLY_DELIVERED))
                .deliveredOrders(salesOrderRepository.countByCreatedByIdAndStatus(currentUserId, SalesOrderStatus.DELIVERED))
                .cancelledOrders(salesOrderRepository.countByCreatedByIdAndStatus(currentUserId, SalesOrderStatus.CANCELLED))
                .deletedOrders(salesOrderRepository.countByCreatedByIdAndStatus(currentUserId, SalesOrderStatus.DELETED))
                .recentOrders(recentPage.getContent())
                .build();
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getDashboardSummary() {
        LocalDate today = LocalDate.now();
        LocalDate thisWeekStart = today.minusDays(6);
        LocalDate prevWeekStart = today.minusDays(13);
        LocalDate prevWeekEnd = today.minusDays(7);
        YearMonth currentMonth = YearMonth.from(today);
        YearMonth prevMonth = currentMonth.minusMonths(1);

        List<LowStockItemResponse> lowStockProducts = inventoryService.getLowStockProducts(null, null);
        BigDecimal totalValue = safeDecimal(inventoryRepository.calculateTotalInventoryValue());

        // KPI 1: Total Production & WoW growth
        BigDecimal totalProductionUnits = safeDecimal(
                productionOrderRepository.sumTotalProducedUnits(EXCLUDED_PRODUCTION_STATUSES));
        BigDecimal thisWeekProd = safeDecimal(
                productionOrderRepository.sumProducedUnitsBetween(EXCLUDED_PRODUCTION_STATUSES, thisWeekStart, today));
        BigDecimal prevWeekProd = safeDecimal(
                productionOrderRepository.sumProducedUnitsBetween(EXCLUDED_PRODUCTION_STATUSES, prevWeekStart, prevWeekEnd));
        BigDecimal productionGrowthPercent = computePercentChange(thisWeekProd, prevWeekProd);

        // KPI 2: Sales Orders & WoW growth
        long totalSalesOrders = salesOrderRepository.countActiveOrders(EXCLUDED_SALES_STATUSES);
        long thisWeekSalesCount = salesOrderRepository.countActiveOrdersBetween(EXCLUDED_SALES_STATUSES, thisWeekStart, today);
        long prevWeekSalesCount = salesOrderRepository.countActiveOrdersBetween(EXCLUDED_SALES_STATUSES, prevWeekStart, prevWeekEnd);
        BigDecimal salesOrdersGrowthPercent = computePercentChange(
                BigDecimal.valueOf(thisWeekSalesCount), BigDecimal.valueOf(prevWeekSalesCount));

        // KPI 3: Total Revenue & MoM growth
        BigDecimal totalRevenue = safeDecimal(salesOrderRepository.sumActiveRevenue(EXCLUDED_SALES_STATUSES));
        BigDecimal thisMonthRevenue = safeDecimal(salesOrderRepository.sumActiveRevenueBetween(
                EXCLUDED_SALES_STATUSES, currentMonth.atDay(1), today));
        BigDecimal prevMonthRevenue = safeDecimal(salesOrderRepository.sumActiveRevenueBetween(
                EXCLUDED_SALES_STATUSES, prevMonth.atDay(1), prevMonth.atEndOfMonth()));
        BigDecimal revenueGrowthPercent = computePercentChange(thisMonthRevenue, prevMonthRevenue);

        // KPI 4: Raw Material Stock & 7-day net change %
        BigDecimal totalRawMaterialStock = safeDecimal(
                inventoryRepository.sumAvailableQuantityByProductType(ProductType.RAW_MATERIAL));
        BigDecimal rawNetDelta7d = safeDecimal(
                stockTransactionRepository.sumNetStockChangeSince(
                        ProductType.RAW_MATERIAL, today.minusDays(7).atStartOfDay()));
        BigDecimal rawStock7DaysAgo = totalRawMaterialStock.subtract(rawNetDelta7d);
        BigDecimal rawMaterialStockChangePercent = computePercentChange(totalRawMaterialStock, rawStock7DaysAgo);

        // Chart 1: Production vs Sales (Last 6 Months)
        List<DashboardSummaryResponse.MonthlyMetricPoint> monthlyProductionVsSales = buildMonthlyProductionVsSales(currentMonth);

        // Chart 2: Product Wise Production
        List<DashboardSummaryResponse.ProductProductionShare> productWiseProduction = buildProductWiseProduction();
        BigDecimal productWiseTotalUnits = productWiseProduction.stream()
                .map(DashboardSummaryResponse.ProductProductionShare::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        // Chart 3: Order Status Breakdown
        List<DashboardSummaryResponse.OrderStatusShare> orderStatusBreakdown = buildOrderStatusBreakdown();
        long orderStatusTotalCount = orderStatusBreakdown.stream()
                .mapToLong(DashboardSummaryResponse.OrderStatusShare::getCount)
                .sum();

        // Table 1: Recent Sales Orders (Top 5)
        List<DashboardSummaryResponse.RecentSalesOrderItem> recentSalesOrders = buildRecentSalesOrders();

        // Table 2: Low Stock Alerts (Top 5 materials with Low / Ok status)
        List<DashboardSummaryResponse.StockAlertItem> stockAlerts = buildStockAlerts();

        // Table 3: Production Schedule (This Week, fallback to latest active orders)
        List<DashboardSummaryResponse.ProductionScheduleItem> productionSchedule = buildProductionSchedule(today);

        // Table 4: Recent Activities (Latest 6 audit/stock events)
        List<DashboardSummaryResponse.RecentActivityItem> recentActivities = buildRecentActivities();

        return DashboardSummaryResponse.builder()
                .totalProducts(productRepository.countByActiveTrue())
                .totalCustomers(customerRepository.countByActiveTrue())
                .totalSuppliers(supplierRepository.countByActiveTrue())
                .totalEmployees(userRepository.countByActiveTrue())
                .totalWarehouses(warehouseRepository.countByActiveTrue())
                .totalRawMaterials(productRepository.countByProductTypeAndActiveTrue(ProductType.RAW_MATERIAL))
                .totalFinishedGoods(productRepository.countByProductTypeAndActiveTrue(ProductType.FINISHED_GOOD))
                .totalInventoryValue(totalValue.setScale(2, RoundingMode.HALF_UP))
                .lowStockProductsCount(lowStockProducts.size())
                .pendingPurchaseOrders(purchaseOrderRepository.countByStatusIn(List.of(
                        PurchaseOrderStatus.DRAFT,
                        PurchaseOrderStatus.PENDING,
                        PurchaseOrderStatus.APPROVED,
                        PurchaseOrderStatus.PARTIALLY_RECEIVED)))
                .pendingSalesOrders(salesOrderRepository.countByStatusIn(List.of(
                        SalesOrderStatus.DRAFT,
                        SalesOrderStatus.CONFIRMED,
                        SalesOrderStatus.PARTIALLY_DELIVERED)))
                .activeProductionOrders(productionOrderRepository.countByStatusIn(List.of(
                        ProductionOrderStatus.PLANNED,
                        ProductionOrderStatus.APPROVED,
                        ProductionOrderStatus.IN_PROGRESS)))
                .completedProductionOrders(productionOrderRepository.countByStatus(ProductionOrderStatus.COMPLETED))
                .lowStockProducts(lowStockProducts)
                .totalProductionUnits(totalProductionUnits.setScale(2, RoundingMode.HALF_UP))
                .productionGrowthPercent(productionGrowthPercent)
                .totalSalesOrders(totalSalesOrders)
                .salesOrdersGrowthPercent(salesOrdersGrowthPercent)
                .totalRevenue(totalRevenue.setScale(2, RoundingMode.HALF_UP))
                .revenueGrowthPercent(revenueGrowthPercent)
                .totalRawMaterialStock(totalRawMaterialStock.setScale(2, RoundingMode.HALF_UP))
                .rawMaterialStockChangePercent(rawMaterialStockChangePercent)
                .monthlyProductionVsSales(monthlyProductionVsSales)
                .productWiseTotalUnits(productWiseTotalUnits)
                .productWiseProduction(productWiseProduction)
                .orderStatusTotalCount(orderStatusTotalCount)
                .orderStatusBreakdown(orderStatusBreakdown)
                .recentSalesOrders(recentSalesOrders)
                .stockAlerts(stockAlerts)
                .productionSchedule(productionSchedule)
                .recentActivities(recentActivities)
                .build();
    }

    private List<DashboardSummaryResponse.MonthlyMetricPoint> buildMonthlyProductionVsSales(YearMonth currentMonth) {
        YearMonth startMonth = currentMonth.minusMonths(5);
        LocalDate fromDate = startMonth.atDay(1);

        Map<YearMonth, BigDecimal> prodByMonth = new HashMap<>();
        for (Object[] row : productionOrderRepository.findMonthlyProductionTotals(EXCLUDED_PRODUCTION_STATUSES, fromDate)) {
            int year = ((Number) row[0]).intValue();
            int month = ((Number) row[1]).intValue();
            prodByMonth.put(YearMonth.of(year, month), safeDecimal((BigDecimal) row[2]));
        }

        Map<YearMonth, BigDecimal> salesByMonth = new HashMap<>();
        for (Object[] row : salesOrderRepository.findMonthlySalesQuantities(EXCLUDED_SALES_STATUSES, fromDate)) {
            int year = ((Number) row[0]).intValue();
            int month = ((Number) row[1]).intValue();
            salesByMonth.put(YearMonth.of(year, month), safeDecimal((BigDecimal) row[2]));
        }

        List<DashboardSummaryResponse.MonthlyMetricPoint> points = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            YearMonth ym = startMonth.plusMonths(i);
            points.add(DashboardSummaryResponse.MonthlyMetricPoint.builder()
                    .monthKey(ym.toString())
                    .label(ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH))
                    .productionQty(prodByMonth.getOrDefault(ym, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP))
                    .salesQty(salesByMonth.getOrDefault(ym, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP))
                    .build());
        }
        return points;
    }

    private List<DashboardSummaryResponse.ProductProductionShare> buildProductWiseProduction() {
        List<Object[]> rows = productionOrderRepository.findProductWiseProductionTotals(EXCLUDED_PRODUCTION_STATUSES);
        if (rows.isEmpty()) {
            return List.of();
        }

        BigDecimal totalActual = rows.stream()
                .map(r -> safeDecimal((BigDecimal) r[2]))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean useActual = totalActual.compareTo(BigDecimal.ZERO) > 0;

        record ProductQty(Long id, String name, BigDecimal qty) {}
        List<ProductQty> items = rows.stream()
                .map(r -> new ProductQty(
                        (Long) r[0],
                        (String) r[1],
                        useActual ? safeDecimal((BigDecimal) r[2]) : safeDecimal((BigDecimal) r[3])))
                .filter(p -> p.qty().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Comparator.comparing(ProductQty::qty).reversed())
                .toList();

        if (items.isEmpty()) {
            return List.of();
        }

        BigDecimal grandTotal = items.stream()
                .map(ProductQty::qty)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<DashboardSummaryResponse.ProductProductionShare> shares = new ArrayList<>();
        int maxDirect = items.size() > 6 ? 5 : items.size();
        for (int i = 0; i < maxDirect; i++) {
            ProductQty p = items.get(i);
            BigDecimal pct = p.qty().multiply(BigDecimal.valueOf(100))
                    .divide(grandTotal, 1, RoundingMode.HALF_UP);
            shares.add(DashboardSummaryResponse.ProductProductionShare.builder()
                    .productId(p.id())
                    .productName(p.name())
                    .quantity(p.qty().setScale(2, RoundingMode.HALF_UP))
                    .percentage(pct)
                    .build());
        }

        if (items.size() > 6) {
            BigDecimal othersQty = items.subList(5, items.size()).stream()
                    .map(ProductQty::qty)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal othersPct = othersQty.multiply(BigDecimal.valueOf(100))
                    .divide(grandTotal, 1, RoundingMode.HALF_UP);
            shares.add(DashboardSummaryResponse.ProductProductionShare.builder()
                    .productId(null)
                    .productName("Others")
                    .quantity(othersQty.setScale(2, RoundingMode.HALF_UP))
                    .percentage(othersPct)
                    .build());
        }

        return shares;
    }

    private List<DashboardSummaryResponse.OrderStatusShare> buildOrderStatusBreakdown() {
        Map<String, Long> bucketCounts = new LinkedHashMap<>();
        bucketCounts.put("PENDING", 0L);
        bucketCounts.put("IN_PRODUCTION", 0L);
        bucketCounts.put("READY_TO_DISPATCH", 0L);
        bucketCounts.put("DISPATCHED", 0L);
        bucketCounts.put("DELIVERED", 0L);

        Map<String, String> bucketLabels = Map.of(
                "PENDING", "Pending",
                "IN_PRODUCTION", "In Production",
                "READY_TO_DISPATCH", "Ready to Dispatch",
                "DISPATCHED", "Dispatched",
                "DELIVERED", "Delivered");

        long total = 0L;
        for (Object[] row : salesOrderRepository.countByStatusGrouped(EXCLUDED_SALES_STATUSES)) {
            SalesOrderStatus status = (SalesOrderStatus) row[0];
            long count = ((Number) row[1]).longValue();
            String bucket = mapSalesStatusToBucket(status);
            bucketCounts.merge(bucket, count, Long::sum);
            total += count;
        }

        long finalTotal = total;
        List<DashboardSummaryResponse.OrderStatusShare> result = new ArrayList<>();
        for (Map.Entry<String, Long> entry : bucketCounts.entrySet()) {
            BigDecimal pct = finalTotal == 0
                    ? BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
                    : BigDecimal.valueOf(entry.getValue() * 100.0 / finalTotal).setScale(1, RoundingMode.HALF_UP);
            result.add(DashboardSummaryResponse.OrderStatusShare.builder()
                    .key(entry.getKey())
                    .label(bucketLabels.get(entry.getKey()))
                    .count(entry.getValue())
                    .percentage(pct)
                    .build());
        }
        return result;
    }

    private String mapSalesStatusToBucket(SalesOrderStatus status) {
        return switch (status) {
            case IN_PRODUCTION -> "IN_PRODUCTION";
            case PRODUCTION_COMPLETED, READY_FOR_DISPATCH_APPROVAL, READY_FOR_DISPATCH, DISPATCH_APPROVED -> "READY_TO_DISPATCH";
            case DISPATCH_IN_PROGRESS, PARTIALLY_DELIVERED -> "DISPATCHED";
            case DELIVERED, COMPLETED -> "DELIVERED";
            default -> "PENDING";
        };
    }

    private List<DashboardSummaryResponse.RecentSalesOrderItem> buildRecentSalesOrders() {
        List<Long> ids = salesOrderRepository.findRecentOrderIds(PageRequest.of(0, 5));
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, SalesOrder> orderById = salesOrderRepository.findWithCustomerAndItemsByIdIn(ids).stream()
                .collect(Collectors.toMap(SalesOrder::getId, Function.identity()));

        List<DashboardSummaryResponse.RecentSalesOrderItem> result = new ArrayList<>();
        for (Long id : ids) {
            SalesOrder so = orderById.get(id);
            if (so == null) continue;
            List<SalesOrderItem> items = so.getItems() == null ? List.of() : so.getItems();
            String primaryProduct = items.isEmpty()
                    ? "—"
                    : items.get(0).getProduct().getName();
            BigDecimal totalQty = items.stream()
                    .map(i -> safeDecimal(i.getOrderedQuantity()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            result.add(DashboardSummaryResponse.RecentSalesOrderItem.builder()
                    .id(so.getId())
                    .soNumber(so.getSoNumber())
                    .customerName(so.getCustomer() != null ? so.getCustomer().getName() : "—")
                    .primaryProductName(primaryProduct)
                    .itemCount(items.size())
                    .totalQuantity(totalQty.setScale(2, RoundingMode.HALF_UP))
                    .status(so.getStatus().name())
                    .statusLabel(formatSalesStatusLabel(so.getStatus()))
                    .orderDate(so.getOrderDate())
                    .grandTotal(safeDecimal(so.getGrandTotal()).setScale(2, RoundingMode.HALF_UP))
                    .build());
        }
        return result;
    }

    private String formatSalesStatusLabel(SalesOrderStatus status) {
        return switch (status) {
            case DRAFT -> "Draft";
            case PENDING_REVIEW, PENDING_APPROVAL, WAITING_PRODUCTION_APPROVAL -> "Pending";
            case CONFIRMED -> "Confirmed";
            case IN_PRODUCTION -> "In Production";
            case PRODUCTION_COMPLETED, READY_FOR_DISPATCH_APPROVAL, READY_FOR_DISPATCH, DISPATCH_APPROVED -> "Ready to Dispatch";
            case DISPATCH_IN_PROGRESS, PARTIALLY_DELIVERED -> "Dispatched";
            case DELIVERED, COMPLETED -> "Delivered";
            case REJECTED -> "Rejected";
            case CANCELLED -> "Cancelled";
            case DELETED -> "Deleted";
        };
    }

    private List<DashboardSummaryResponse.StockAlertItem> buildStockAlerts() {
        List<Object[]> rows = inventoryRepository.findAllStockThresholdItems();
        if (rows.isEmpty()) {
            return List.of();
        }

        List<DashboardSummaryResponse.StockAlertItem> mapped = rows.stream()
                .map(row -> {
                    BigDecimal reorderLevel = safeDecimal((BigDecimal) row[5]);
                    BigDecimal currentStock = safeDecimal((BigDecimal) row[6]);
                    boolean isLow = currentStock.compareTo(reorderLevel) < 0;
                    ProductType type = (ProductType) row[3];
                    return DashboardSummaryResponse.StockAlertItem.builder()
                            .productId((Long) row[0])
                            .productCode((String) row[1])
                            .materialName((String) row[2])
                            .productType(type.name())
                            .unitSymbol((String) row[4])
                            .currentStock(currentStock.setScale(2, RoundingMode.HALF_UP))
                            .reorderLevel(reorderLevel.setScale(2, RoundingMode.HALF_UP))
                            .status(isLow ? "LOW" : "OK")
                            .build();
                })
                .sorted(Comparator
                        .comparing((DashboardSummaryResponse.StockAlertItem a) -> "LOW".equals(a.getStatus()) ? 0 : 1)
                        .thenComparing(a -> ProductType.RAW_MATERIAL.name().equals(a.getProductType()) ? 0 : 1)
                        .thenComparing(a -> a.getReorderLevel().compareTo(BigDecimal.ZERO) > 0
                                ? a.getCurrentStock().divide(a.getReorderLevel(), 4, RoundingMode.HALF_UP)
                                : BigDecimal.ONE))
                .limit(5)
                .toList();

        return mapped;
    }

    private List<DashboardSummaryResponse.ProductionScheduleItem> buildProductionSchedule(LocalDate today) {
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

        List<ProductionOrder> orders = productionOrderRepository.findScheduleBetween(
                EXCLUDED_PRODUCTION_STATUSES, weekStart, weekEnd, PageRequest.of(0, 5));

        if (orders.size() < 4) {
            orders = productionOrderRepository.findRecentActive(EXCLUDED_PRODUCTION_STATUSES, PageRequest.of(0, 5));
        }

        return orders.stream()
                .map(po -> {
                    BigDecimal planned = safeDecimal(po.getPlannedQuantity());
                    BigDecimal completed = po.getQaPassedQuantity() != null && po.getQaPassedQuantity().compareTo(BigDecimal.ZERO) > 0
                            ? po.getQaPassedQuantity()
                            : safeDecimal(po.getProducedQuantity());
                    if (po.getStatus() == ProductionOrderStatus.COMPLETED && completed.compareTo(BigDecimal.ZERO) == 0) {
                        completed = planned;
                    }

                    int progress;
                    if (po.getStatus() == ProductionOrderStatus.COMPLETED) {
                        progress = 100;
                    } else if (planned.compareTo(BigDecimal.ZERO) > 0 && completed.compareTo(BigDecimal.ZERO) > 0) {
                        progress = completed.multiply(BigDecimal.valueOf(100))
                                .divide(planned, 0, RoundingMode.HALF_UP)
                                .min(BigDecimal.valueOf(100))
                                .max(BigDecimal.ZERO)
                                .intValue();
                    } else {
                        progress = estimateStageProgress(po.getStatus());
                    }

                    String displayStatus = switch (po.getStatus()) {
                        case COMPLETED -> "Completed";
                        case DRAFT, PLANNED, APPROVED, MATERIAL_CHECK_PENDING, MATERIAL_SHORTAGE, WAITING_PURCHASE -> "Not Started";
                        default -> "In Progress";
                    };

                    return DashboardSummaryResponse.ProductionScheduleItem.builder()
                            .id(po.getId())
                            .productionOrderNumber(po.getProductionOrderNumber())
                            .productName(po.getFinishedProduct() != null ? po.getFinishedProduct().getName() : "—")
                            .unitSymbol(po.getFinishedProduct() != null && po.getFinishedProduct().getUnit() != null
                                    ? po.getFinishedProduct().getUnit().getSymbol() : "")
                            .plannedQuantity(planned.setScale(2, RoundingMode.HALF_UP))
                            .completedQuantity(completed.setScale(2, RoundingMode.HALF_UP))
                            .progressPercent(progress)
                            .status(po.getStatus().name())
                            .displayStatus(displayStatus)
                            .productionDate(po.getProductionDate())
                            .build();
                })
                .toList();
    }

    private int estimateStageProgress(ProductionOrderStatus status) {
        return switch (status) {
            case MATERIALS_RESERVED -> 20;
            case IN_PROGRESS -> 50;
            case COMPLETION_SUBMITTED, PENDING_APPROVAL -> 80;
            case QUALITY_INSPECTION -> 90;
            case COMPLETED -> 100;
            default -> 0;
        };
    }

    private List<DashboardSummaryResponse.RecentActivityItem> buildRecentActivities() {
        List<AuditLog> logs = auditLogRepository.findTop6ByModuleNotIgnoreCaseOrderByPerformedAtDescIdDesc("AUTH");
        List<DashboardSummaryResponse.RecentActivityItem> activities = new ArrayList<>();

        for (AuditLog log : logs) {
            String desc = (log.getDetails() != null && !log.getDetails().isBlank())
                    ? sanitizeActivityDetail(log.getDetails())
                    : formatFallbackAuditDescription(log);
            activities.add(DashboardSummaryResponse.RecentActivityItem.builder()
                    .id(log.getId())
                    .timestamp(log.getPerformedAt())
                    .module(log.getModule())
                    .action(log.getAction())
                    .documentNumber(log.getDocumentNumber())
                    .description(desc)
                    .tone(resolveActivityTone(log.getAction(), log.getModule()))
                    .build());
        }

        if (activities.size() < 5) {
            List<StockTransaction> txs = stockTransactionRepository.findTop6ByOrderByCreatedAtDescIdDesc();
            for (StockTransaction tx : txs) {
                if (activities.size() >= 6) break;
                String productName = tx.getProduct() != null ? tx.getProduct().getName() : "Item";
                String unit = tx.getProduct() != null && tx.getProduct().getUnit() != null
                        ? tx.getProduct().getUnit().getSymbol() : "";
                String qtyText = tx.getQuantity().stripTrailingZeros().toPlainString()
                        + (unit.isEmpty() ? "" : " " + unit);
                String desc = switch (tx.getTransactionType()) {
                    case PURCHASE_IN -> String.format("Goods receipt %s received (%s - %s)", tx.getTransactionNumber(), productName, qtyText);
                    case PRODUCTION_IN -> String.format("Production output %s stocked (%s - %s)", tx.getTransactionNumber(), productName, qtyText);
                    case PRODUCTION_OUT -> String.format("Materials issued %s (%s - %s)", tx.getTransactionNumber(), productName, qtyText);
                    case SALES_OUT -> String.format("Sales dispatch %s delivered (%s - %s)", tx.getTransactionNumber(), productName, qtyText);
                    case STOCK_TRANSFER_IN, STOCK_TRANSFER_OUT -> String.format("Stock transfer %s (%s - %s)", tx.getTransactionNumber(), productName, qtyText);
                    default -> String.format("Stock updated %s (%s - %s)", tx.getTransactionNumber(), productName, qtyText);
                };
                String tone = switch (tx.getTransactionType()) {
                    case PURCHASE_IN, PRODUCTION_IN, STOCK_TRANSFER_IN -> "green";
                    case SALES_OUT, PRODUCTION_OUT, STOCK_TRANSFER_OUT -> "amber";
                    default -> "blue";
                };
                activities.add(DashboardSummaryResponse.RecentActivityItem.builder()
                        .id(tx.getId())
                        .timestamp(tx.getCreatedAt())
                        .module("INVENTORY")
                        .action(tx.getTransactionType().name())
                        .documentNumber(tx.getTransactionNumber())
                        .description(desc)
                        .tone(tone)
                        .build());
            }
        }

        return activities.stream()
                .sorted(Comparator.comparing(
                        DashboardSummaryResponse.RecentActivityItem::getTimestamp,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(6)
                .toList();
    }

    private String sanitizeActivityDetail(String detail) {
        int ipIdx = detail.indexOf(" | IP:");
        if (ipIdx > 0) {
            return detail.substring(0, ipIdx).trim();
        }
        int clientIdx = detail.indexOf(" | Client:");
        if (clientIdx > 0) {
            return detail.substring(0, clientIdx).trim();
        }
        return detail.trim();
    }

    private String formatFallbackAuditDescription(AuditLog log) {
        String actionText = log.getAction() != null ? log.getAction().replace("_", " ").toLowerCase(Locale.ENGLISH) : "updated";
        String doc = log.getDocumentNumber() != null ? " " + log.getDocumentNumber() : "";
        String actor = log.getPerformedByUsername() != null ? " by " + log.getPerformedByUsername() : "";
        String entity = log.getEntityType() != null ? log.getEntityType().replace("_", " ") : log.getModule();
        return entity + doc + " " + actionText + actor;
    }

    private String resolveActivityTone(String action, String module) {
        String a = action == null ? "" : action.toUpperCase(Locale.ENGLISH);
        if (a.contains("REJECT") || a.contains("FAIL") || a.contains("DELETE") || a.contains("CANCEL") || a.contains("SHORTAGE") || a.contains("ALERT")) {
            return "red";
        }
        if (a.contains("COMPLETE") || a.contains("APPROVE") || a.contains("DELIVER") || a.contains("PASS") || a.contains("RECEIVE")) {
            return "green";
        }
        if (a.contains("REQUEST") || a.contains("PENDING") || a.contains("ADJUST")) {
            return "amber";
        }
        return "blue";
    }

    private BigDecimal computePercentChange(BigDecimal current, BigDecimal previous) {
        BigDecimal cur = safeDecimal(current);
        BigDecimal prev = safeDecimal(previous);
        if (prev.compareTo(BigDecimal.ZERO) == 0) {
            if (cur.compareTo(BigDecimal.ZERO) == 0) {
                return BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
            }
            return BigDecimal.valueOf(100.0).setScale(1, RoundingMode.HALF_UP);
        }
        return cur.subtract(prev)
                .multiply(BigDecimal.valueOf(100))
                .divide(prev.abs(), 1, RoundingMode.HALF_UP);
    }

    private BigDecimal safeDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryResponse> getCurrentStockReport(
            Long warehouseId, Long productId, ProductType productType, String search,
            int page, int size, String sortBy, String sortDir) {
        return inventoryService.getInventory(warehouseId, productId, productType, search, page, size, sortBy, sortDir);
    }

    @Transactional(readOnly = true)
    public List<LowStockItemResponse> getLowStockReport(ProductType productType, String search) {
        return inventoryService.getLowStockProducts(productType, search);
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderResponse> getPurchaseReport(
            Long supplierId, PurchaseOrderStatus status, LocalDate fromDate, LocalDate toDate,
            String search, int page, int size, String sortBy, String sortDir) {
        return purchaseOrderService.getPurchaseOrders(supplierId, status, fromDate, toDate, search, page, size, sortBy, sortDir);
    }

    @Transactional(readOnly = true)
    public PageResponse<SalesOrderResponse> getSalesReport(
            Long customerId, SalesOrderStatus status, LocalDate fromDate, LocalDate toDate,
            String search, int page, int size, String sortBy, String sortDir) {
        return salesOrderService.getSalesOrders(customerId, status, fromDate, toDate, search, page, size, sortBy, sortDir);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductionOrderResponse> getProductionReport(
            Long finishedProductId, Long warehouseId, ProductionOrderStatus status,
            LocalDate fromDate, LocalDate toDate, String search,
            int page, int size, String sortBy, String sortDir) {
        return productionOrderService.getProductionOrders(
                finishedProductId, warehouseId, status, fromDate, toDate, search, page, size, sortBy, sortDir);
    }

    @Transactional(readOnly = true)
    public PageResponse<StockTransactionResponse> getStockTransactionReport(
            Long productId, Long warehouseId, StockTransactionType transactionType,
            LocalDateTime fromDate, LocalDateTime toDate, String search,
            int page, int size, String sortBy, String sortDir) {
        return inventoryService.getTransactions(
                productId, warehouseId, transactionType, fromDate, toDate, search, page, size, sortBy, sortDir);
    }

    @Transactional(readOnly = true)
    public PageResponse<RawMaterialConsumptionReportItem> getRawMaterialConsumptionReport(
            Long rawMaterialId, Long productionOrderId, LocalDate fromDate, LocalDate toDate,
            String search, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<RawMaterialConsumptionReportItem> result = productionMaterialRepository
                .searchConsumption(rawMaterialId, productionOrderId, fromDate, toDate, search, pageable)
                .map(this::toConsumptionReportItem);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public List<WarehouseInventoryReportItem> getWarehouseWiseInventoryReport(Long warehouseId) {
        return inventoryRepository.getWarehouseWiseSummary(warehouseId).stream()
                .map(row -> WarehouseInventoryReportItem.builder()
                        .warehouseId((Long) row[0])
                        .warehouseCode((String) row[1])
                        .warehouseName((String) row[2])
                        .location((String) row[3])
                        .distinctProductsCount(((Number) row[4]).longValue())
                        .totalQuantityOnHand(toScale((BigDecimal) row[5], 4))
                        .totalReservedQuantity(toScale((BigDecimal) row[6], 4))
                        .totalAvailableQuantity(toScale((BigDecimal) row[7], 4))
                        .totalInventoryValue(toScale((BigDecimal) row[8], 2))
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductStockReportItem> getProductWiseStockReport(ProductType productType, String search) {
        return inventoryRepository.getProductWiseStockSummary(productType, search).stream()
                .map(row -> {
                    BigDecimal minStock = toScale((BigDecimal) row[7], 4);
                    BigDecimal available = toScale((BigDecimal) row[10], 4);
                    boolean lowStock = minStock.compareTo(BigDecimal.ZERO) > 0 && available.compareTo(minStock) < 0;
                    return ProductStockReportItem.builder()
                            .productId((Long) row[0])
                            .productCode((String) row[1])
                            .productName((String) row[2])
                            .productType((ProductType) row[3])
                            .categoryName((String) row[4])
                            .unitSymbol((String) row[5])
                            .unitCostPrice(toScale((BigDecimal) row[6], 2))
                            .minimumStock(minStock)
                            .totalQuantityOnHand(toScale((BigDecimal) row[8], 4))
                            .totalReservedQuantity(toScale((BigDecimal) row[9], 4))
                            .totalAvailableQuantity(available)
                            .totalStockValue(toScale((BigDecimal) row[11], 2))
                            .lowStock(lowStock)
                            .build();
                })
                .toList();
    }

    private RawMaterialConsumptionReportItem toConsumptionReportItem(ProductionMaterial pm) {
        BigDecimal variance = pm.getActualConsumedQuantity().subtract(pm.getPlannedQuantity()).setScale(4, RoundingMode.HALF_UP);
        return RawMaterialConsumptionReportItem.builder()
                .productionOrderId(pm.getProductionOrder().getId())
                .productionOrderNumber(pm.getProductionOrder().getProductionOrderNumber())
                .productionDate(pm.getProductionOrder().getProductionDate())
                .productionStatus(pm.getProductionOrder().getStatus())
                .finishedProductName(pm.getProductionOrder().getFinishedProduct().getName())
                .warehouseName(pm.getProductionOrder().getWarehouse().getName())
                .rawMaterialId(pm.getRawMaterial().getId())
                .rawMaterialCode(pm.getRawMaterial().getProductCode())
                .rawMaterialName(pm.getRawMaterial().getName())
                .unitSymbol(pm.getUnit().getSymbol())
                .plannedQuantity(pm.getPlannedQuantity())
                .wastagePercentage(pm.getWastagePercentage())
                .issuedQuantity(pm.getIssuedQuantity())
                .actualConsumedQuantity(pm.getActualConsumedQuantity())
                .varianceQuantity(variance)
                .build();
    }

    private BigDecimal toScale(BigDecimal value, int scale) {
        return (value == null ? BigDecimal.ZERO : value).setScale(scale, RoundingMode.HALF_UP);
    }
}
