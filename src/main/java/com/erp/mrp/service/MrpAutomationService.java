package com.erp.mrp.service;

import com.erp.bom.entity.Bom;
import com.erp.bom.entity.BomItem;
import com.erp.bom.service.BomService;
import com.erp.common.enums.ProductionOrderStatus;
import com.erp.common.enums.PurchaseOrderStatus;
import com.erp.common.enums.RoleName;
import com.erp.common.enums.SalesOrderStatus;
import com.erp.common.utils.DocumentNumberGenerator;
import com.erp.exception.BadRequestException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.inventory.service.InventoryService;
import com.erp.notification.service.NotificationService;
import com.erp.product.entity.Product;
import com.erp.production.entity.ProductionMaterial;
import com.erp.production.entity.ProductionOrder;
import com.erp.production.entity.ProductionStatusHistory;
import com.erp.production.repository.ProductionMaterialRepository;
import com.erp.production.repository.ProductionOrderRepository;
import com.erp.production.repository.ProductionStatusHistoryRepository;
import com.erp.purchase.entity.PurchaseOrder;
import com.erp.purchase.entity.PurchaseOrderItem;
import com.erp.purchase.repository.PurchaseOrderRepository;
import com.erp.sales.entity.SalesOrder;
import com.erp.sales.entity.SalesOrderItem;
import com.erp.sales.repository.SalesOrderRepository;
import com.erp.supplier.entity.Supplier;
import com.erp.supplier.repository.SupplierRepository;
import com.erp.user.entity.User;
import com.erp.warehouse.entity.Warehouse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class MrpAutomationService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal DEFAULT_TAX_PCT = new BigDecimal("18.00");
    private static final String REF_PRODUCTION_ORDER = "PRODUCTION_ORDER";
    private static final String REF_PURCHASE_ORDER = "PURCHASE_ORDER";
    private static final String REF_SALES_ORDER = "SALES_ORDER";

    private static final List<PurchaseOrderStatus> ACTIVE_PO_STATUSES = List.of(
            PurchaseOrderStatus.DRAFT,
            PurchaseOrderStatus.PENDING,
            PurchaseOrderStatus.APPROVED,
            PurchaseOrderStatus.PARTIALLY_RECEIVED
    );

    private final ProductionOrderRepository productionOrderRepository;
    private final ProductionMaterialRepository productionMaterialRepository;
    private final ProductionStatusHistoryRepository statusHistoryRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final SupplierRepository supplierRepository;
    private final BomService bomService;
    private final InventoryService inventoryService;
    private final NotificationService notificationService;

    /**
     * Triggered when Manager/Admin APPROVES a received Sales Order.
     * - If 100% of final products are reserved -> directly approves for Warehouse dispatch (READY_FOR_DISPATCH).
     * - If any product is short -> approves for Production (IN_PRODUCTION):
     *     * Creates linked Production Order(s) carrying sales_order_id (soNumber).
     *     * If raw materials are available -> sets Production Order directly to APPROVED so Production can start immediately.
     *     * If raw materials are short -> sets Production Order to PLANNED and auto-creates Draft PO linked to both SO & PROD.
     */
    @Transactional
    public void onSalesOrderApproved(SalesOrder so, User approver) {
        boolean anyShortage = so.getItems().stream()
                .anyMatch(item -> item.getOrderedQuantity().subtract(item.getReservedQuantity()).compareTo(BigDecimal.ZERO) > 0);

        if (!anyShortage) {
            // Do NOT auto-authorize Warehouse Dispatch silently — require explicit Manager/Admin Stage 5 Dispatch Authorization!
            so.setStatus(SalesOrderStatus.READY_FOR_DISPATCH_APPROVAL);
            so.setDispatchApproved(false);
            salesOrderRepository.save(so);

            notificationService.notifyRoles(
                    List.of(RoleName.ADMIN, RoleName.MANAGER),
                    "Dispatch Approval Required",
                    String.format("%s (%s) has 100%% stock reserved in %s. Review and explicitly authorize Warehouse Dispatch.",
                            so.getSoNumber(), so.getCustomer().getName(), so.getWarehouse().getName()),
                    "DISPATCH_APPROVAL_REQUIRED",
                    REF_SALES_ORDER,
                    so.getId(),
                    "PENDING",
                    approver
            );

            if (so.getCreatedBy() != null && !so.getCreatedBy().getId().equals(approver.getId())) {
                notificationService.notifyUser(
                        so.getCreatedBy(),
                        "Sales Order Stock Reserved — Pending Dispatch Approval",
                        String.format("%s approved %s with 100%% stock reserved. Pending Manager/Admin dispatch authorization.",
                                approver.getUsername(), so.getSoNumber()),
                        "SALES_ORDER_APPROVED",
                        REF_SALES_ORDER,
                        so.getId(),
                        "APPROVED",
                        approver
                );
            }
            return;
        }

        // Partial or Zero Stock -> Approved for Production
        so.setStatus(SalesOrderStatus.IN_PRODUCTION);
        so.setDispatchApproved(false);
        salesOrderRepository.save(so);

        List<String> createdProdNumbers = new ArrayList<>();
        // Track cumulative raw material demand across all production orders generated from this Sales Order
        Map<Long, BigDecimal> cumulativePlannedRm = new HashMap<>();

        for (SalesOrderItem item : so.getItems()) {
            BigDecimal shortage = item.getOrderedQuantity()
                    .subtract(item.getReservedQuantity())
                    .setScale(4, RoundingMode.HALF_UP);

            if (shortage.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            Product finishedProduct = item.getProduct();
            Bom activeBom;
            try {
                activeBom = bomService.findActiveBomEntityForProduct(finishedProduct.getId());
            } catch (ResourceNotFoundException ex) {
                log.warn("No ACTIVE BOM found for product {} when approving SO {}", finishedProduct.getProductCode(), so.getSoNumber());
                notificationService.notifyRoles(
                        List.of(RoleName.ADMIN, RoleName.MANAGER, RoleName.PRODUCTION),
                        "Active BOM Missing for Approved Order",
                        String.format("%s approved for production, needs %s %s of %s, but no ACTIVE BOM exists.",
                                so.getSoNumber(), shortage.stripTrailingZeros().toPlainString(),
                                finishedProduct.getUnit().getSymbol(), finishedProduct.getName()),
                        "BOM_MISSING_ALERT",
                        REF_SALES_ORDER,
                        so.getId(),
                        "INFO",
                        approver
                );
                continue;
            }

            if (activeBom.getItems().isEmpty()) {
                continue;
            }

            LocalDate prodDate = LocalDate.now();
            LocalDate expectedCompletion = (so.getExpectedDeliveryDate() != null && !so.getExpectedDeliveryDate().isBefore(prodDate))
                    ? so.getExpectedDeliveryDate()
                    : prodDate.plusDays(3);

            // Check whether all raw materials for this batch are available AFTER accounting for prior batches in this SO
            boolean allRmAvailable = true;
            for (BomItem bomItem : activeBom.getItems()) {
                Long rmId = bomItem.getRawMaterial().getId();
                BigDecimal requiredQty = bomService.calculateTotalMaterialRequired(bomItem, shortage);
                BigDecimal priorPlanned = cumulativePlannedRm.getOrDefault(rmId, BigDecimal.ZERO);
                BigDecimal avail = inventoryService.getAvailableQuantity(rmId, so.getWarehouse().getId());
                if (avail.subtract(priorPlanned).compareTo(requiredQty) < 0) {
                    allRmAvailable = false;
                    break;
                }
            }
            for (BomItem bomItem : activeBom.getItems()) {
                Long rmId = bomItem.getRawMaterial().getId();
                BigDecimal requiredQty = bomService.calculateTotalMaterialRequired(bomItem, shortage);
                cumulativePlannedRm.merge(rmId, requiredQty, BigDecimal::add);
            }

            ProductionOrderStatus initialProdStatus = allRmAvailable
                    ? ProductionOrderStatus.APPROVED
                    : ProductionOrderStatus.MATERIAL_SHORTAGE;

            ProductionOrder order = ProductionOrder.builder()
                    .productionOrderNumber(DocumentNumberGenerator.generate("PROD"))
                    .finishedProduct(finishedProduct)
                    .bom(activeBom)
                    .warehouse(so.getWarehouse())
                    .salesOrder(so)
                    .plannedQuantity(shortage)
                    .producedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .rejectedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .productionDate(prodDate)
                    .expectedCompletionDate(expectedCompletion)
                    .status(initialProdStatus)
                    .materialsIssued(false)
                    .materialsReserved(false)
                    .remarks(String.format("Authorized for Sales Order %s (Shortage: %s %s)",
                            so.getSoNumber(), shortage.stripTrailingZeros().toPlainString(), finishedProduct.getUnit().getSymbol()))
                    .createdBy(approver)
                    .approvedBy(approver)
                    .approvedAt(LocalDateTime.now())
                    .build();

            for (BomItem bomItem : activeBom.getItems()) {
                BigDecimal requiredQty = bomService.calculateTotalMaterialRequired(bomItem, shortage);
                order.addMaterial(ProductionMaterial.builder()
                        .rawMaterial(bomItem.getRawMaterial())
                        .unit(bomItem.getUnit())
                        .plannedQuantity(requiredQty)
                        .reservedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                        .wastagePercentage(bomItem.getWastagePercentage())
                        .issuedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                        .actualConsumedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                        .returnedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                        .build());
            }

            order.addStatusHistory(ProductionStatusHistory.builder()
                    .fromStatus(null)
                    .toStatus(initialProdStatus)
                    .remarks(allRmAvailable
                            ? "Authorized for Production from Sales Order " + so.getSoNumber() + " (raw materials available — ready to reserve)"
                            : "Authorized for Production from Sales Order " + so.getSoNumber() + " (raw material shortage — raise Purchase Requisition)")
                    .changedBy(approver)
                    .changedAt(LocalDateTime.now())
                    .build());

            ProductionOrder savedOrder = productionOrderRepository.saveAndFlush(order);
            createdProdNumbers.add(savedOrder.getProductionOrderNumber());

            if (allRmAvailable) {
                notificationService.notifyRoles(
                        List.of(RoleName.PRODUCTION),
                        "Production Approved & Ready for Material Reservation",
                        String.format("%s for %s (%s %s of %s) approved by %s. Open Raw Material Check to reserve materials and start production.",
                                savedOrder.getProductionOrderNumber(), so.getSoNumber(),
                                shortage.stripTrailingZeros().toPlainString(), finishedProduct.getUnit().getSymbol(),
                                finishedProduct.getName(), approver.getUsername()),
                        "PRODUCTION_APPROVED",
                        REF_PRODUCTION_ORDER,
                        savedOrder.getId(),
                        "APPROVED",
                        approver
                );
            } else {
                notificationService.notifyRoles(
                        List.of(RoleName.PRODUCTION),
                        "Raw Material Shortage Detected",
                        String.format("%s created for %s (%s %s of %s). Raw material shortage detected — open Material Check to submit a Purchase Requisition.",
                                savedOrder.getProductionOrderNumber(), so.getSoNumber(),
                                shortage.stripTrailingZeros().toPlainString(), finishedProduct.getUnit().getSymbol(),
                                finishedProduct.getName()),
                        "RAW_MATERIAL_SHORTAGE",
                        REF_PRODUCTION_ORDER,
                        savedOrder.getId(),
                        "INFO",
                        approver
                );
            }
        }

        if (so.getCreatedBy() != null && !so.getCreatedBy().getId().equals(approver.getId())) {
            notificationService.notifyUser(
                    so.getCreatedBy(),
                    "Sales Order Approved for Production",
                    String.format("%s approved %s for production (%s). Dispatch will be authorized once manufacturing completes.",
                            approver.getUsername(), so.getSoNumber(), String.join(", ", createdProdNumbers)),
                    "SALES_ORDER_APPROVED",
                    REF_SALES_ORDER,
                    so.getId(),
                    "APPROVED",
                    approver
            );
        }
    }

    /**
     * Checks all BOM raw materials for a Production Order in its warehouse.
     * Auto-creates a DRAFT Purchase Order linked to BOTH productionOrder and salesOrder (soNumber)
     * when any raw material is short.
     */
    @Transactional
    public Optional<PurchaseOrder> checkAndTriggerRawMaterialPurchase(ProductionOrder order, User actor, boolean throwIfNoShortage) {
        if (order.getStatus() == ProductionOrderStatus.COMPLETED
                || order.getStatus() == ProductionOrderStatus.PENDING_APPROVAL
                || order.getStatus() == ProductionOrderStatus.CANCELLED
                || order.getStatus() == ProductionOrderStatus.REJECTED) {
            if (throwIfNoShortage) {
                throw new BadRequestException("Cannot order raw materials for production order in status: " + order.getStatus());
            }
            return Optional.empty();
        }

        if (Boolean.TRUE.equals(order.getMaterialsIssued())) {
            if (throwIfNoShortage) {
                throw new BadRequestException("Raw materials have already been issued for " + order.getProductionOrderNumber());
            }
            return Optional.empty();
        }

        if (!throwIfNoShortage && purchaseOrderRepository.existsByProductionOrderIdAndStatusIn(order.getId(), ACTIVE_PO_STATUSES)) {
            return Optional.empty();
        }

        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        Map<Product, BigDecimal> shortages = new LinkedHashMap<>();

        for (ProductionMaterial pm : materials) {
            BigDecimal alreadyAllocated = pm.getReservedQuantity().add(pm.getIssuedQuantity());
            BigDecimal remainingRequired = pm.getPlannedQuantity().subtract(alreadyAllocated).max(BigDecimal.ZERO);
            BigDecimal available = inventoryService.getAvailableQuantity(pm.getRawMaterial().getId(), order.getWarehouse().getId());
            BigDecimal shortage = remainingRequired.subtract(available).setScale(4, RoundingMode.HALF_UP);
            if (shortage.compareTo(BigDecimal.ZERO) > 0) {
                shortages.put(pm.getRawMaterial(), shortage);
            }
        }

        if (shortages.isEmpty()) {
            if (throwIfNoShortage) {
                throw new BadRequestException("All raw materials are already available for " + order.getProductionOrderNumber());
            }
            return Optional.empty();
        }

        Optional<Supplier> defaultSupplierOpt = supplierRepository.findFirstByActiveTrueOrderByIdAsc();
        if (defaultSupplierOpt.isEmpty()) {
            if (throwIfNoShortage) {
                throw new BadRequestException("No active supplier found to generate a raw material purchase order");
            }
            return Optional.empty();
        }

        Supplier supplier = defaultSupplierOpt.get();
        LocalDate today = LocalDate.now();
        String soTag = order.getSalesOrder() != null ? " | SO: " + order.getSalesOrder().getSoNumber() : "";

        PurchaseOrder po = PurchaseOrder.builder()
                .poNumber(DocumentNumberGenerator.generate("PO"))
                .supplier(supplier)
                .productionOrder(order)
                .salesOrder(order.getSalesOrder())
                .targetWarehouse(order.getWarehouse())
                .orderDate(today)
                .expectedDeliveryDate(today.plusDays(2))
                .status(PurchaseOrderStatus.DRAFT)
                .remarks(String.format("Auto-created for Raw Material shortage of %s%s (%s) — Receive into %s",
                        order.getProductionOrderNumber(), soTag, order.getFinishedProduct().getName(), order.getWarehouse().getWarehouseCode()))
                .createdBy(actor)
                .build();

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;
        List<String> summaryParts = new ArrayList<>();

        for (Map.Entry<Product, BigDecimal> entry : shortages.entrySet()) {
            Product rm = entry.getKey();
            BigDecimal qty = entry.getValue().setScale(4, RoundingMode.HALF_UP);
            BigDecimal unitPrice = rm.getCostPrice() != null ? rm.getCostPrice().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineBase = qty.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTax = lineBase.multiply(DEFAULT_TAX_PCT).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = lineBase.add(lineTax).setScale(2, RoundingMode.HALF_UP);

            subtotal = subtotal.add(lineBase);
            totalTax = totalTax.add(lineTax);

            po.addItem(PurchaseOrderItem.builder()
                    .product(rm)
                    .orderedQuantity(qty)
                    .receivedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .pendingQuantity(qty)
                    .unitPrice(unitPrice)
                    .taxPercentage(DEFAULT_TAX_PCT)
                    .lineTotal(lineTotal)
                    .build());

            summaryParts.add(rm.getProductCode() + ": " + qty.stripTrailingZeros().toPlainString());
        }

        po.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        po.setTaxAmount(totalTax.setScale(2, RoundingMode.HALF_UP));
        po.setGrandTotal(subtotal.add(totalTax).setScale(2, RoundingMode.HALF_UP));

        PurchaseOrder savedPo = purchaseOrderRepository.saveAndFlush(po);

        notificationService.notifyRoles(
                List.of(RoleName.ADMIN, RoleName.MANAGER),
                "Raw Material Shortage — Draft PO Created",
                String.format("Draft PO %s created for %s%s (Target WH: %s). Short items: %s. Review and approve to issue to supplier.",
                        savedPo.getPoNumber(), order.getProductionOrderNumber(), soTag, order.getWarehouse().getWarehouseCode(),
                        String.join(", ", summaryParts)),
                "RAW_MATERIAL_SHORTAGE_PO",
                REF_PURCHASE_ORDER,
                savedPo.getId(),
                "INFO",
                actor
        );

        return Optional.of(savedPo);
    }

    /**
     * Triggered when Warehouse receives Raw Materials via GRN.
     * - Re-checks waiting DRAFT/PLANNED production orders in that warehouse.
     * - If parent Sales Order was ALREADY approved by Manager/Admin, auto-promotes Production Order
     *   to APPROVED so Production team can immediately start manufacturing!
     */
    @Transactional
    public void onGoodsReceived(PurchaseOrder po, Warehouse receivedWarehouse, User actor) {
        List<ProductionOrderStatus> waitingStatuses = List.of(
                ProductionOrderStatus.DRAFT,
                ProductionOrderStatus.PLANNED,
                ProductionOrderStatus.MATERIAL_CHECK_PENDING,
                ProductionOrderStatus.MATERIAL_SHORTAGE,
                ProductionOrderStatus.WAITING_PURCHASE,
                ProductionOrderStatus.APPROVED
        );
        Set<Long> checkedIds = new HashSet<>();
        List<ProductionOrder> candidates = new ArrayList<>();

        if (po.getProductionOrder() != null) {
            ProductionOrder linked = po.getProductionOrder();
            if (waitingStatuses.contains(linked.getStatus())
                    && !Boolean.TRUE.equals(linked.getMaterialsIssued())
                    && linked.getWarehouse().getId().equals(receivedWarehouse.getId())) {
                candidates.add(linked);
                checkedIds.add(linked.getId());
            }
        }

        List<ProductionOrder> waitingInWh = productionOrderRepository.findByWarehouseIdAndStatusIn(
                receivedWarehouse.getId(), waitingStatuses);
        for (ProductionOrder p : waitingInWh) {
            if (!Boolean.TRUE.equals(p.getMaterialsIssued()) && checkedIds.add(p.getId())) {
                candidates.add(p);
            }
        }

        for (ProductionOrder prod : candidates) {
            List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(prod.getId());
            boolean allReady = true;
            for (ProductionMaterial pm : materials) {
                BigDecimal needed = pm.getPlannedQuantity()
                        .subtract(pm.getReservedQuantity())
                        .subtract(pm.getIssuedQuantity())
                        .max(BigDecimal.ZERO);
                if (needed.compareTo(BigDecimal.ZERO) <= 0) {
                    continue;
                }
                BigDecimal avail = inventoryService.getAvailableQuantity(pm.getRawMaterial().getId(), prod.getWarehouse().getId());
                if (avail.compareTo(needed) < 0) {
                    allReady = false;
                    break;
                }
            }

            if (allReady && (prod.getStatus() == ProductionOrderStatus.WAITING_PURCHASE
                    || prod.getStatus() == ProductionOrderStatus.MATERIAL_SHORTAGE
                    || prod.getStatus() == ProductionOrderStatus.MATERIAL_CHECK_PENDING)) {
                ProductionOrderStatus prev = prod.getStatus();
                prod.setStatus(ProductionOrderStatus.APPROVED);
                productionOrderRepository.save(prod);

                statusHistoryRepository.save(ProductionStatusHistory.builder()
                        .productionOrder(prod)
                        .fromStatus(prev)
                        .toStatus(ProductionOrderStatus.APPROVED)
                        .remarks("Raw materials accepted via " + po.getPoNumber() + " — ready for material re-verification & reservation")
                        .changedBy(actor)
                        .changedAt(LocalDateTime.now())
                        .build());
            }

            // Stage 3 Step 5: Notify Production team to re-verify material availability & reserve stock
            if (allReady || (po.getProductionOrder() != null && po.getProductionOrder().getId().equals(prod.getId()))) {
                notificationService.notifyRoles(
                        List.of(RoleName.PRODUCTION),
                        "Raw Materials Received — Re-verify Material Availability",
                        String.format("Raw materials have been received and accepted into inventory. Production order %s is ready for material availability re-verification.",
                                prod.getProductionOrderNumber()),
                        "RAW_MATERIALS_RECEIVED",
                        REF_PRODUCTION_ORDER,
                        prod.getId(),
                        "INFO",
                        actor
                );
            }
        }
    }

    /**
     * Stage 4 Step 5: Triggered when Production Completion is approved and accepted finished goods enter inventory.
     * - Reserves finished goods for the linked Sales Order.
     * - When 100% of Sales Order items are reserved -> sets SO to READY_FOR_DISPATCH_APPROVAL and notifies Manager/Admin.
     */
    @Transactional
    public void onProductionCompletionApproved(ProductionOrder order, BigDecimal acceptedQty, User approver) {
        if (order.getSalesOrder() == null || acceptedQty == null || acceptedQty.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }

        SalesOrder so = salesOrderRepository.findByIdForUpdate(order.getSalesOrder().getId()).orElse(null);
        if (so == null || (so.getStatus() != SalesOrderStatus.IN_PRODUCTION
                && so.getStatus() != SalesOrderStatus.CONFIRMED
                && so.getStatus() != SalesOrderStatus.PRODUCTION_COMPLETED)) {
            return;
        }

        for (SalesOrderItem item : so.getItems()) {
            if (item.getProduct().getId().equals(order.getFinishedProduct().getId())) {
                BigDecimal unreservedNeed = item.getPendingQuantity()
                        .subtract(item.getReservedQuantity())
                        .max(BigDecimal.ZERO)
                        .setScale(4, RoundingMode.HALF_UP);
                if (unreservedNeed.compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal toReserve = unreservedNeed.min(acceptedQty);
                    BigDecimal reservedNow = inventoryService.reserveAvailableUpTo(item.getProduct(), so.getWarehouse(), toReserve);
                    if (reservedNow.compareTo(BigDecimal.ZERO) > 0) {
                        item.setReservedQuantity(item.getReservedQuantity().add(reservedNow).setScale(4, RoundingMode.HALF_UP));
                    }
                }
            }
        }

        boolean allItemsReserved = so.getItems().stream()
                .allMatch(i -> i.getReservedQuantity().compareTo(i.getPendingQuantity()) >= 0);

        if (allItemsReserved) {
            so.setStatus(SalesOrderStatus.READY_FOR_DISPATCH_APPROVAL);
            so.setDispatchApproved(false);
            salesOrderRepository.save(so);

            notificationService.notifyRoles(
                    List.of(RoleName.ADMIN, RoleName.MANAGER),
                    "Production Completed — Dispatch Approval Required",
                    String.format("Production completed successfully. Sales order %s is ready for dispatch approval.",
                            so.getSoNumber()),
                    "DISPATCH_APPROVAL_REQUIRED",
                    REF_SALES_ORDER,
                    so.getId(),
                    "PENDING",
                    approver
            );
        } else {
            salesOrderRepository.save(so);
        }
    }
}
