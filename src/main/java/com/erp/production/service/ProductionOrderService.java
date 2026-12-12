package com.erp.production.service;

import com.erp.audit.service.AuditService;
import com.erp.bom.entity.Bom;
import com.erp.bom.entity.BomItem;
import com.erp.bom.service.BomService;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.*;
import com.erp.common.utils.DocumentNumberGenerator;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.InsufficientStockException;
import com.erp.exception.InvalidStatusTransitionException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.inventory.entity.Inventory;
import com.erp.inventory.repository.InventoryRepository;
import com.erp.inventory.service.InventoryService;
import com.erp.mrp.service.MrpAutomationService;
import com.erp.notification.service.NotificationService;
import com.erp.product.entity.Product;
import com.erp.product.service.ProductService;
import com.erp.production.dto.*;
import com.erp.production.entity.*;
import com.erp.production.repository.*;
import com.erp.purchase.entity.PurchaseOrder;
import com.erp.purchase.repository.PurchaseOrderRepository;
import com.erp.requisition.entity.PurchaseRequisition;
import com.erp.requisition.repository.PurchaseRequisitionRepository;
import com.erp.security.SecurityUtils;
import com.erp.supplier.entity.Supplier;
import com.erp.supplier.repository.SupplierRepository;
import com.erp.user.entity.User;
import com.erp.warehouse.entity.Warehouse;
import com.erp.warehouse.service.WarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Manages Manufacturing Production Orders and the QA Team Inspection Gate (Stages 2 & 4).
 *
 * Step-by-step lifecycle of a Production Order:
 * 1. APPROVED / MATERIAL_CHECK_PENDING -> Production checks BOM raw materials against warehouse stock.
 *    - If shortage exists -> status becomes MATERIAL_SHORTAGE / WAITING_PURCHASE and PR is raised.
 *    - If all materials are available -> Production clicks "Reserve Raw Materials" -> MATERIALS_RESERVED.
 * 2. MATERIALS_RESERVED -> Production clicks "Start Production" (issues materials) -> IN_PROGRESS.
 * 3. IN_PROGRESS -> Production submits completed batch counts -> QUALITY_INSPECTION (sent to QA Team).
 * 4. QUALITY_INSPECTION -> QA Team inspects finished units:
 *    - QA PASS -> Finished goods added to warehouse stock -> COMPLETED (triggers Stage 5 Dispatch Review).
 *    - QA FAIL -> Returned to IN_PROGRESS for rework with mandatory QA remarks.
 */
@Service
@RequiredArgsConstructor
public class ProductionOrderService {

    private static final String NOTIF_REF_PRODUCTION_ORDER = "PRODUCTION_ORDER";

    private final ProductionOrderRepository productionOrderRepository;
    private final ProductionMaterialRepository productionMaterialRepository;
    private final ProductionStatusHistoryRepository statusHistoryRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseRequisitionRepository purchaseRequisitionRepository;
    private final InventoryRepository inventoryRepository;
    private final SupplierRepository supplierRepository;
    private final ProductService productService;
    private final BomService bomService;
    private final WarehouseService warehouseService;
    private final InventoryService inventoryService;
    private final NotificationService notificationService;
    private final MrpAutomationService mrpAutomationService;
    private final AuditService auditService;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public PageResponse<ProductionOrderResponse> getProductionOrders(
            Long finishedProductId, Long warehouseId, ProductionOrderStatus status,
            LocalDate fromDate, LocalDate toDate, String search,
            int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<ProductionOrderResponse> result = productionOrderRepository
                .search(finishedProductId, warehouseId, status, fromDate, toDate, search, pageable)
                .map(po -> toResponse(po, false));
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public ProductionOrderResponse getById(Long id) {
        ProductionOrder order = findHeaderById(id);
        return toResponse(order, true);
    }

    @Transactional
    public ProductionOrderResponse create(ProductionOrderRequest request) {
        Product finishedProduct = productService.findEntity(request.getFinishedProductId());
        if (!Boolean.TRUE.equals(finishedProduct.getActive())) {
            throw new BadRequestException("Finished product '" + finishedProduct.getName() + "' is inactive");
        }
        if (finishedProduct.getProductType() != ProductType.FINISHED_GOOD) {
            throw new BadRequestException("Production orders can only be created for FINISHED_GOOD products");
        }

        if (request.getExpectedCompletionDate() != null
                && request.getExpectedCompletionDate().isBefore(request.getProductionDate())) {
            throw new BadRequestException("Expected completion date cannot be before production date");
        }

        Bom activeBom = bomService.findActiveBomEntityForProduct(finishedProduct.getId());
        if (activeBom.getItems().isEmpty()) {
            throw new BadRequestException("Active BOM '" + activeBom.getBomCode() + "' has no raw material items");
        }

        Warehouse warehouse = warehouseService.findActiveEntity(request.getWarehouseId());
        User actor = securityUtils.getCurrentUser();
        BigDecimal plannedQty = request.getPlannedQuantity().setScale(4, RoundingMode.HALF_UP);
        ProductionOrderStatus initialStatus = Boolean.TRUE.equals(request.getPlanImmediately())
                ? ProductionOrderStatus.PLANNED
                : ProductionOrderStatus.DRAFT;

        ProductionOrder order = ProductionOrder.builder()
                .productionOrderNumber(DocumentNumberGenerator.generate("PROD"))
                .finishedProduct(finishedProduct)
                .bom(activeBom)
                .warehouse(warehouse)
                .plannedQuantity(plannedQty)
                .producedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                .rejectedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                .productionDate(request.getProductionDate())
                .expectedCompletionDate(request.getExpectedCompletionDate())
                .status(initialStatus)
                .materialsIssued(false)
                .remarks(request.getRemarks())
                .createdBy(actor)
                .build();

        for (BomItem bomItem : activeBom.getItems()) {
            BigDecimal requiredQty = bomService.calculateTotalMaterialRequired(bomItem, plannedQty);
            ProductionMaterial material = ProductionMaterial.builder()
                    .rawMaterial(bomItem.getRawMaterial())
                    .unit(bomItem.getUnit())
                    .plannedQuantity(requiredQty)
                    .wastagePercentage(bomItem.getWastagePercentage())
                    .issuedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .actualConsumedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .build();
            order.addMaterial(material);
        }

        order.addStatusHistory(ProductionStatusHistory.builder()
                .fromStatus(null)
                .toStatus(initialStatus)
                .remarks("Production order created using BOM " + activeBom.getBomCode() + " (v" + activeBom.getVersion() + ")")
                .changedBy(actor)
                .changedAt(LocalDateTime.now())
                .build());

        ProductionOrder saved = productionOrderRepository.saveAndFlush(order);

        // Automatically check raw materials and create a Draft PO if any components are short
        Optional<PurchaseOrder> autoPo = mrpAutomationService.checkAndTriggerRawMaterialPurchase(saved, actor, false);

        if (initialStatus == ProductionOrderStatus.PLANNED) {
            String poSuffix = autoPo.map(po -> " Raw materials short — Draft PO " + po.getPoNumber() + " auto-created.")
                    .orElse("");
            notificationService.notifyRoles(
                    List.of(RoleName.ADMIN, RoleName.MANAGER),
                    "Production Approval Required",
                    String.format("%s created by %s for %s %s of %s.%s",
                            saved.getProductionOrderNumber(), actor.getUsername(),
                            plannedQty.stripTrailingZeros().toPlainString(), finishedProduct.getUnit().getSymbol(),
                            finishedProduct.getName(), poSuffix),
                    "PRODUCTION_APPROVAL_REQUIRED",
                    NOTIF_REF_PRODUCTION_ORDER,
                    saved.getId(),
                    "PENDING",
                    actor
            );
        }

        return toResponse(findHeaderById(saved.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse plan(Long id) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.DRAFT) {
            throw new InvalidStatusTransitionException("Only DRAFT production orders can be moved to PLANNED. Current status: " + order.getStatus());
        }
        User actor = securityUtils.getCurrentUser();
        ProductionOrderStatus prev = order.getStatus();
        order.setStatus(ProductionOrderStatus.PLANNED);
        productionOrderRepository.save(order);
        recordHistory(order, prev, ProductionOrderStatus.PLANNED, "Production order planned", actor);
        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse approve(Long id) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.DRAFT && order.getStatus() != ProductionOrderStatus.PLANNED) {
            throw new InvalidStatusTransitionException(
                    "Only DRAFT or PLANNED production orders can be approved. Current status: " + order.getStatus());
        }

        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        validateMaterialAvailability(order, materials);

        User actor = securityUtils.getCurrentUser();
        ProductionOrderStatus prev = order.getStatus();
        order.setStatus(ProductionOrderStatus.APPROVED);
        order.setApprovedBy(actor);
        order.setApprovedAt(LocalDateTime.now());
        productionOrderRepository.save(order);
        recordHistory(order, prev, ProductionOrderStatus.APPROVED, "Production order approved", actor);

        notificationService.resolvePendingNotifications(NOTIF_REF_PRODUCTION_ORDER, order.getId(), "APPROVED");
        notificationService.notifyRoles(
                List.of(RoleName.PRODUCTION),
                "Production Order Approved",
                String.format("%s (%s) approved by %s. Ready for raw material check, reservation, and manufacturing.",
                        order.getProductionOrderNumber(), order.getFinishedProduct().getName(), actor.getUsername()),
                "PRODUCTION_APPROVED",
                NOTIF_REF_PRODUCTION_ORDER,
                order.getId(),
                "APPROVED",
                actor
        );
        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse reject(Long id, RejectProductionRequest request) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.DRAFT && order.getStatus() != ProductionOrderStatus.PLANNED) {
            throw new InvalidStatusTransitionException(
                    "Only DRAFT or PLANNED production orders can be rejected. Current status: " + order.getStatus());
        }

        User actor = securityUtils.getCurrentUser();
        releaseReservedMaterials(order);
        String reason = request.getReason().trim();
        ProductionOrderStatus prev = order.getStatus();
        order.setStatus(ProductionOrderStatus.REJECTED);
        order.setRejectionReason(reason);
        order.setRejectedBy(actor);
        order.setRejectedAt(LocalDateTime.now());
        productionOrderRepository.save(order);
        recordHistory(order, prev, ProductionOrderStatus.REJECTED, "Rejected: " + reason, actor);

        notificationService.resolvePendingNotifications(NOTIF_REF_PRODUCTION_ORDER, order.getId(), "REJECTED");
        notificationService.notifyRoles(
                List.of(RoleName.PRODUCTION),
                "Production Order Rejected",
                String.format("%s (%s) was rejected by %s. Reason: %s",
                        order.getProductionOrderNumber(), order.getFinishedProduct().getName(), actor.getUsername(), reason),
                "PRODUCTION_REJECTED",
                NOTIF_REF_PRODUCTION_ORDER,
                order.getId(),
                "REJECTED",
                actor
        );
        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse orderShortMaterials(Long id) {
        ProductionOrder order = lockOrder(id);
        User actor = securityUtils.getCurrentUser();
        mrpAutomationService.checkAndTriggerRawMaterialPurchase(order, actor, true);
        return toResponse(findHeaderById(order.getId()), true);
    }

    /**
     * Stage 2 & Stage 4 Step 1: Raw Material Availability Popup payload with exact BOM requirements,
     * physical/reserved/available stock, shortages, and active Purchase Requisition linkage.
     */
    @Transactional(readOnly = true)
    public MaterialAvailabilityResponse getMaterialAvailability(Long id) {
        ProductionOrder order = findHeaderById(id);
        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        Bom bom = bomService.findWithItems(order.getBom().getId());
        Map<Long, BigDecimal> bomPerUnit = bom.getItems().stream()
                .collect(Collectors.toMap(bi -> bi.getRawMaterial().getId(), BomItem::getRequiredQuantity, (a, b) -> a));

        Supplier defaultSupplier = supplierRepository.findFirstByActiveTrueOrderByIdAsc().orElse(null);
        List<PurchaseRequisition> activePrs = purchaseRequisitionRepository.findByProductionOrderIdAndStatusIn(
                order.getId(), List.of(PurchaseRequisitionStatus.PENDING_APPROVAL, PurchaseRequisitionStatus.APPROVED));

        boolean allAvailable = true;
        List<MaterialAvailabilityResponse.MaterialLine> lines = new ArrayList<>();

        for (ProductionMaterial pm : materials) {
            BigDecimal alreadyAllocated = pm.getReservedQuantity().add(pm.getIssuedQuantity());
            BigDecimal remainingReq = pm.getPlannedQuantity().subtract(alreadyAllocated).max(BigDecimal.ZERO)
                    .setScale(4, RoundingMode.HALF_UP);

            Optional<Inventory> invOpt = inventoryRepository.findByProductIdAndWarehouseId(
                    pm.getRawMaterial().getId(), order.getWarehouse().getId());
            BigDecimal physical = invOpt.map(Inventory::getQuantityOnHand).orElse(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            BigDecimal reserved = invOpt.map(Inventory::getReservedQuantity).orElse(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            BigDecimal available = invOpt.map(Inventory::getAvailableQuantity).orElse(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);

            BigDecimal shortage = remainingReq.subtract(available).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            if (shortage.compareTo(BigDecimal.ZERO) > 0) {
                allAvailable = false;
            }

            lines.add(MaterialAvailabilityResponse.MaterialLine.builder()
                    .rawMaterialId(pm.getRawMaterial().getId())
                    .rawMaterialCode(pm.getRawMaterial().getProductCode())
                    .rawMaterialName(pm.getRawMaterial().getName())
                    .unitSymbol(pm.getUnit().getSymbol())
                    .bomQuantityPerUnit(bomPerUnit.getOrDefault(pm.getRawMaterial().getId(), BigDecimal.ONE))
                    .wastagePercentage(pm.getWastagePercentage())
                    .totalRequiredQuantity(pm.getPlannedQuantity())
                    .alreadyReservedQuantity(pm.getReservedQuantity())
                    .alreadyIssuedQuantity(pm.getIssuedQuantity())
                    .remainingRequiredQuantity(remainingReq)
                    .physicalStock(physical)
                    .reservedStock(reserved)
                    .availableStock(available)
                    .shortageQuantity(shortage)
                    .estimatedUnitCost(pm.getRawMaterial().getCostPrice())
                    .suggestedSupplierName(defaultSupplier != null ? defaultSupplier.getName() : null)
                    .build());
        }

        boolean canReserve = allAvailable
                && !Boolean.TRUE.equals(order.getMaterialsIssued())
                && (order.getStatus() == ProductionOrderStatus.APPROVED
                || order.getStatus() == ProductionOrderStatus.MATERIAL_CHECK_PENDING
                || order.getStatus() == ProductionOrderStatus.MATERIAL_SHORTAGE
                || order.getStatus() == ProductionOrderStatus.WAITING_PURCHASE
                || order.getStatus() == ProductionOrderStatus.MATERIALS_RESERVED);

        return MaterialAvailabilityResponse.builder()
                .productionOrderId(order.getId())
                .productionOrderNumber(order.getProductionOrderNumber())
                .salesOrderId(order.getSalesOrder() != null ? order.getSalesOrder().getId() : null)
                .salesOrderNumber(order.getSalesOrder() != null ? order.getSalesOrder().getSoNumber() : null)
                .finishedProductId(order.getFinishedProduct().getId())
                .finishedProductCode(order.getFinishedProduct().getProductCode())
                .finishedProductName(order.getFinishedProduct().getName())
                .finishedProductUnit(order.getFinishedProduct().getUnit().getSymbol())
                .warehouseId(order.getWarehouse().getId())
                .warehouseCode(order.getWarehouse().getWarehouseCode())
                .warehouseName(order.getWarehouse().getName())
                .status(order.getStatus())
                .plannedQuantity(order.getPlannedQuantity())
                .allMaterialsAvailable(allAvailable)
                .materialsReserved(Boolean.TRUE.equals(order.getMaterialsReserved()))
                .materialsIssued(Boolean.TRUE.equals(order.getMaterialsIssued()))
                .canReserveAndStart(canReserve)
                .hasPendingRequisition(!activePrs.isEmpty())
                .activeRequisitionNumber(activePrs.isEmpty() ? null : activePrs.get(0).getPrNumber())
                .materials(lines)
                .build();
    }

    /**
     * Stage 2 Case A & Stage 4 Step 1: Reserve all required raw materials WITHOUT deducting physical stock.
     * Transitions production order to MATERIALS_RESERVED so Production Supervisor can start manufacturing.
     */
    @Transactional
    public ProductionOrderResponse reserveMaterials(Long id) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.APPROVED
                && order.getStatus() != ProductionOrderStatus.MATERIAL_CHECK_PENDING
                && order.getStatus() != ProductionOrderStatus.MATERIAL_SHORTAGE
                && order.getStatus() != ProductionOrderStatus.WAITING_PURCHASE) {
            throw new InvalidStatusTransitionException(
                    "Materials can only be reserved for APPROVED or waiting production orders. Current status: " + order.getStatus());
        }
        if (Boolean.TRUE.equals(order.getMaterialsReserved()) || Boolean.TRUE.equals(order.getMaterialsIssued())) {
            throw new BadRequestException("Raw materials are already reserved or issued for " + order.getProductionOrderNumber());
        }

        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        List<ProductionMaterial> sorted = materials.stream()
                .sorted(Comparator.comparing(pm -> pm.getRawMaterial().getId()))
                .toList();

        // Pre-validate full availability of remaining unreserved quantities before locking/reserving
        List<String> shortages = new ArrayList<>();
        for (ProductionMaterial pm : sorted) {
            BigDecimal needed = pm.getPlannedQuantity()
                    .subtract(pm.getReservedQuantity())
                    .subtract(pm.getIssuedQuantity())
                    .max(BigDecimal.ZERO);
            if (needed.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal avail = inventoryService.getAvailableQuantity(pm.getRawMaterial().getId(), order.getWarehouse().getId());
            if (avail.compareTo(needed) < 0) {
                shortages.add(String.format("%s (Need %s, Avail %s)",
                        pm.getRawMaterial().getName(), needed.stripTrailingZeros().toPlainString(), avail.stripTrailingZeros().toPlainString()));
            }
        }
        if (!shortages.isEmpty()) {
            order.setStatus(ProductionOrderStatus.MATERIAL_SHORTAGE);
            productionOrderRepository.save(order);
            throw new InsufficientStockException("Cannot reserve raw materials — insufficient stock: " + String.join("; ", shortages));
        }

        User actor = securityUtils.getCurrentUser();
        for (ProductionMaterial pm : sorted) {
            BigDecimal toReserve = pm.getPlannedQuantity()
                    .subtract(pm.getReservedQuantity())
                    .subtract(pm.getIssuedQuantity())
                    .max(BigDecimal.ZERO);
            if (toReserve.compareTo(BigDecimal.ZERO) > 0) {
                inventoryService.reserveStock(pm.getRawMaterial(), order.getWarehouse(), toReserve);
                pm.setReservedQuantity(pm.getReservedQuantity().add(toReserve).setScale(4, RoundingMode.HALF_UP));
                productionMaterialRepository.save(pm);
            }
        }

        ProductionOrderStatus prev = order.getStatus();
        order.setMaterialsReserved(true);
        order.setStatus(ProductionOrderStatus.MATERIALS_RESERVED);
        productionOrderRepository.save(order);

        recordHistory(order, prev, ProductionOrderStatus.MATERIALS_RESERVED,
                "All required raw materials reserved in " + order.getWarehouse().getWarehouseCode() + " (physical stock unchanged until production starts)",
                actor);
        auditService.log("PRODUCTION", "RESERVE_MATERIALS", NOTIF_REF_PRODUCTION_ORDER,
                order.getId(), order.getProductionOrderNumber(),
                "Reserved all BOM raw materials in " + order.getWarehouse().getWarehouseCode(), actor);

        notificationService.notifyRoles(
                List.of(RoleName.PRODUCTION),
                "Raw Materials Reserved — Production Ready to Start",
                String.format("%s has all raw materials reserved and allocated. Production can start now.",
                        order.getProductionOrderNumber()),
                "PRODUCTION_READY_TO_START",
                NOTIF_REF_PRODUCTION_ORDER,
                order.getId(),
                "INFO",
                actor
        );

        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse issueMaterials(Long id) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.APPROVED && order.getStatus() != ProductionOrderStatus.MATERIALS_RESERVED) {
            throw new InvalidStatusTransitionException(
                    "Materials can only be issued for APPROVED or MATERIALS_RESERVED production orders. Current status: " + order.getStatus());
        }
        if (Boolean.TRUE.equals(order.getMaterialsIssued())) {
            throw new BadRequestException("Materials have already been issued for production order " + order.getProductionOrderNumber());
        }

        User actor = securityUtils.getCurrentUser();
        performMaterialIssuance(order, actor);
        recordHistory(order, order.getStatus(), order.getStatus(),
                "Raw materials issued from warehouse " + order.getWarehouse().getWarehouseCode(), actor);

        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse start(Long id) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.MATERIALS_RESERVED
                || !Boolean.TRUE.equals(order.getMaterialsReserved())) {
            throw new InvalidStatusTransitionException(
                    "Raw materials must be checked and reserved (MATERIALS_RESERVED) before starting production. Current status: " + order.getStatus());
        }

        User actor = securityUtils.getCurrentUser();
        if (!Boolean.TRUE.equals(order.getMaterialsIssued())) {
            performMaterialIssuance(order, actor);
        }

        ProductionOrderStatus prev = order.getStatus();
        order.setStatus(ProductionOrderStatus.IN_PROGRESS);
        order.setStartedAt(LocalDateTime.now());
        productionOrderRepository.save(order);
        recordHistory(order, prev, ProductionOrderStatus.IN_PROGRESS, "Production started", actor);
        auditService.log("PRODUCTION", "START_PRODUCTION", NOTIF_REF_PRODUCTION_ORDER,
                order.getId(), order.getProductionOrderNumber(), "Manufacturing started", actor);

        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse recordActualConsumption(Long id, MaterialConsumptionRequest request) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.IN_PROGRESS) {
            throw new InvalidStatusTransitionException(
                    "Actual material consumption can only be recorded while production is IN_PROGRESS. Current status: " + order.getStatus());
        }
        User actor = securityUtils.getCurrentUser();
        applyActualConsumption(order, request.getItems(), actor);
        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse complete(Long id, CompleteProductionRequest request) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() == ProductionOrderStatus.COMPLETED) {
            throw new InvalidStatusTransitionException("Production order " + order.getProductionOrderNumber() + " is already COMPLETED");
        }
        if (order.getStatus() != ProductionOrderStatus.IN_PROGRESS) {
            throw new InvalidStatusTransitionException(
                    "Only IN_PROGRESS production orders can be completed. Current status: " + order.getStatus());
        }
        if (!Boolean.TRUE.equals(order.getMaterialsIssued())) {
            throw new BadRequestException("Cannot complete production order before raw materials have been issued");
        }

        BigDecimal rejectedQty = request.getRejectedQuantity() != null
                ? request.getRejectedQuantity().setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        BigDecimal acceptedQty;
        if (request.getAcceptedQuantity() != null) {
            acceptedQty = request.getAcceptedQuantity().setScale(4, RoundingMode.HALF_UP);
            if (request.getProducedQuantity() != null) {
                BigDecimal declaredProduced = request.getProducedQuantity().setScale(4, RoundingMode.HALF_UP);
                if (declaredProduced.compareTo(acceptedQty.add(rejectedQty)) != 0) {
                    throw new BadRequestException(String.format(
                            "Inconsistent completion report: Produced (%s) must equal Accepted (%s) + Rejected (%s)",
                            declaredProduced, acceptedQty, rejectedQty));
                }
            }
        } else if (request.getProducedQuantity() != null) {
            acceptedQty = request.getProducedQuantity().setScale(4, RoundingMode.HALF_UP);
        } else {
            throw new BadRequestException("Accepted/produced quantity is required");
        }

        BigDecimal totalProcessed = acceptedQty.add(rejectedQty);
        if (totalProcessed.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Sum of accepted and rejected quantities must be greater than zero");
        }
        if (totalProcessed.compareTo(order.getPlannedQuantity()) > 0) {
            throw new BadRequestException(String.format(
                    "Total accepted (%s) + rejected (%s) = %s exceeds planned production quantity (%s)",
                    acceptedQty, rejectedQty, totalProcessed, order.getPlannedQuantity()));
        }

        User actor = securityUtils.getCurrentUser();

        if (request.getActualMaterialConsumptions() != null && !request.getActualMaterialConsumptions().isEmpty()) {
            applyActualConsumption(order, request.getActualMaterialConsumptions(), actor);
        }

        ProductionOrderStatus prev = order.getStatus();
        order.setProducedQuantity(acceptedQty);
        order.setRejectedQuantity(rejectedQty);
        if (request.getProductionLine() != null && !request.getProductionLine().isBlank()) {
            order.setProductionLine(request.getProductionLine().trim());
        }
        if (request.getRemarks() != null && !request.getRemarks().isBlank()) {
            order.setCompletionRemarks(request.getRemarks().trim());
            order.setRemarks(request.getRemarks().trim());
        }
        order.setStatus(ProductionOrderStatus.QUALITY_INSPECTION);
        order.setQaStatus("PENDING");
        order.setQaInspectedBy(null);
        order.setQaInspectedAt(null);
        order.setQaPassedQuantity(null);
        order.setQaFailedQuantity(null);
        order.setQaRemarks(null);
        order.setCompletedAt(LocalDateTime.now());
        productionOrderRepository.save(order);

        String completionNote = (request.getRemarks() != null && !request.getRemarks().isBlank())
                ? request.getRemarks()
                : String.format("Completion report submitted (Total Produced: %s = %s accepted + %s rejected) — sent to QA Team for inspection before warehouse stocking",
                totalProcessed.stripTrailingZeros().toPlainString(),
                acceptedQty.stripTrailingZeros().toPlainString(),
                rejectedQty.stripTrailingZeros().toPlainString());
        recordHistory(order, prev, ProductionOrderStatus.QUALITY_INSPECTION, completionNote, actor);
        auditService.log("PRODUCTION", "SUBMIT_FOR_QA_INSPECTION", NOTIF_REF_PRODUCTION_ORDER,
                order.getId(), order.getProductionOrderNumber(), completionNote, actor);

        String soTag = order.getSalesOrder() != null ? " for " + order.getSalesOrder().getSoNumber() : "";
        notificationService.notifyRoles(
                List.of(RoleName.QA),
                "QA Quality Inspection Required",
                String.format("%s%s completed by %s (%s units of %s). Inspect batch before storing finished goods in %s.",
                        order.getProductionOrderNumber(), soTag, actor.getUsername(),
                        acceptedQty.stripTrailingZeros().toPlainString(),
                        order.getFinishedProduct().getName(),
                        order.getWarehouse().getWarehouseCode()),
                "QA_INSPECTION_REQUIRED",
                NOTIF_REF_PRODUCTION_ORDER,
                order.getId(),
                "PENDING",
                actor
        );

        return toResponse(findHeaderById(order.getId()), true);
    }

    /**
     * QA Team approves a completed production batch after quality inspection.
     * ONLY QA-passed quantities are stored into Warehouse Finished Goods inventory.
     */
    @Transactional
    public ProductionOrderResponse qaApprove(Long id, QaInspectionRequest request) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.QUALITY_INSPECTION) {
            throw new InvalidStatusTransitionException(
                    "Only QUALITY_INSPECTION production orders can be QA approved. Current status: " + order.getStatus());
        }

        BigDecimal submittedQty = order.getProducedQuantity().setScale(4, RoundingMode.HALF_UP);
        BigDecimal passedQty = (request != null && request.getPassedQuantity() != null)
                ? request.getPassedQuantity().setScale(4, RoundingMode.HALF_UP)
                : submittedQty;
        BigDecimal failedQty = (request != null && request.getFailedQuantity() != null)
                ? request.getFailedQuantity().setScale(4, RoundingMode.HALF_UP)
                : submittedQty.subtract(passedQty).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);

        if (passedQty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("QA passed quantity must be greater than zero. Use QA Reject if the entire batch failed inspection.");
        }
        if (passedQty.add(failedQty).compareTo(submittedQty) != 0) {
            throw new BadRequestException(String.format(
                    "QA inspection mismatch: QA Passed (%s) + QA Failed (%s) must equal Production submitted quantity (%s)",
                    passedQty.stripTrailingZeros().toPlainString(),
                    failedQty.stripTrailingZeros().toPlainString(),
                    submittedQty.stripTrailingZeros().toPlainString()));
        }

        User qaInspector = securityUtils.getCurrentUser();
        String qaNotes = (request != null && request.getRemarks() != null && !request.getRemarks().isBlank())
                ? request.getRemarks().trim()
                : "QA inspection passed";

        BigDecimal totalRejected = order.getRejectedQuantity().add(failedQty).setScale(4, RoundingMode.HALF_UP);
        boolean fullyAccepted = passedQty.compareTo(order.getPlannedQuantity()) >= 0;
        ProductionOrderStatus targetStatus = fullyAccepted ? ProductionOrderStatus.COMPLETED : ProductionOrderStatus.IN_PROGRESS;

        order.setProducedQuantity(passedQty);
        order.setRejectedQuantity(totalRejected);
        order.setQaStatus("PASSED");
        order.setQaInspectedBy(qaInspector);
        order.setQaInspectedAt(LocalDateTime.now());
        order.setQaPassedQuantity(passedQty);
        order.setQaFailedQuantity(failedQty);
        order.setQaRemarks(qaNotes);
        order.setCompletionApprovedBy(qaInspector);
        order.setCompletionApprovedAt(LocalDateTime.now());
        order.setStatus(targetStatus);
        productionOrderRepository.save(order);

        // Return any unused raw materials back to warehouse stock if actualConsumed < issued
        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        for (ProductionMaterial pm : materials) {
            if (pm.getIssuedQuantity().compareTo(pm.getActualConsumedQuantity()) > 0
                    && pm.getReturnedQuantity().compareTo(BigDecimal.ZERO) == 0) {
                BigDecimal unused = pm.getIssuedQuantity().subtract(pm.getActualConsumedQuantity()).setScale(4, RoundingMode.HALF_UP);
                if (unused.compareTo(BigDecimal.ZERO) > 0) {
                    inventoryService.addStock(
                            pm.getRawMaterial(),
                            order.getWarehouse(),
                            unused,
                            StockTransactionType.STOCK_ADJUSTMENT,
                            StockReferenceType.PRODUCTION_ORDER,
                            order.getId(),
                            "Unused raw material returned after QA pass on " + order.getProductionOrderNumber(),
                            qaInspector);
                    pm.setReturnedQuantity(unused);
                    productionMaterialRepository.save(pm);
                }
            }
        }

        // Store ONLY QA-passed finished goods into Warehouse inventory
        inventoryService.addStock(
                order.getFinishedProduct(),
                order.getWarehouse(),
                passedQty,
                StockTransactionType.PRODUCTION_IN,
                StockReferenceType.PRODUCTION_ORDER,
                order.getId(),
                String.format("QA passed for %s by %s (Passed: %s, Failed: %s). %s",
                        order.getProductionOrderNumber(), qaInspector.getUsername(),
                        passedQty.stripTrailingZeros().toPlainString(),
                        failedQty.stripTrailingZeros().toPlainString(), qaNotes),
                qaInspector);

        // Auto-reserve for linked Sales Order & notify Manager/Admin for Stage 5 Dispatch Approval when 100% ready
        mrpAutomationService.onProductionCompletionApproved(order, passedQty, qaInspector);

        BigDecimal remainingBalance = order.getPlannedQuantity().subtract(passedQty).max(BigDecimal.ZERO);
        String historyMsg = fullyAccepted
                ? String.format("QA Passed by %s — %s units stored into %s (%s)",
                        qaInspector.getUsername(), passedQty.stripTrailingZeros().toPlainString(),
                        order.getWarehouse().getWarehouseCode(), qaNotes)
                : String.format("Partial QA Pass by %s (%s passed & stocked, %s failed; remaining balance: %s — returned to IN_PROGRESS). %s",
                        qaInspector.getUsername(), passedQty.stripTrailingZeros().toPlainString(),
                        failedQty.stripTrailingZeros().toPlainString(),
                        remainingBalance.stripTrailingZeros().toPlainString(), qaNotes);

        recordHistory(order, ProductionOrderStatus.QUALITY_INSPECTION, targetStatus, historyMsg, qaInspector);
        auditService.recordApproval(NOTIF_REF_PRODUCTION_ORDER, order.getId(), order.getProductionOrderNumber(),
                "QA_PASS", ProductionOrderStatus.QUALITY_INSPECTION.name(), targetStatus.name(), historyMsg, qaInspector);

        notificationService.resolvePendingNotifications(NOTIF_REF_PRODUCTION_ORDER, order.getId(), "APPROVED");
        notificationService.notifyRoles(
                List.of(RoleName.PRODUCTION, RoleName.WAREHOUSE),
                "QA Passed — Finished Goods Stored in Warehouse",
                String.format("%s passed QA inspection by %s. %s units of %s stored in %s.",
                        order.getProductionOrderNumber(), qaInspector.getUsername(),
                        passedQty.stripTrailingZeros().toPlainString(),
                        order.getFinishedProduct().getName(), order.getWarehouse().getWarehouseCode()),
                "QA_PASSED",
                NOTIF_REF_PRODUCTION_ORDER,
                order.getId(),
                "APPROVED",
                qaInspector
        );

        return toResponse(findHeaderById(order.getId()), true);
    }

    /**
     * QA Team rejects a production batch — ZERO stock added to warehouse, returned to IN_PROGRESS for rework.
     */
    @Transactional
    public ProductionOrderResponse qaReject(Long id, QaInspectionRequest request) {
        if (request == null || request.getRemarks() == null || request.getRemarks().isBlank()) {
            throw new BadRequestException("QA rejection reason / defect remarks are mandatory");
        }
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.QUALITY_INSPECTION) {
            throw new InvalidStatusTransitionException(
                    "Only QUALITY_INSPECTION production orders can be QA rejected. Current status: " + order.getStatus());
        }

        User qaInspector = securityUtils.getCurrentUser();
        String reason = request.getRemarks().trim();
        BigDecimal submittedQty = order.getProducedQuantity().setScale(4, RoundingMode.HALF_UP);

        order.setQaStatus("FAILED");
        order.setQaInspectedBy(qaInspector);
        order.setQaInspectedAt(LocalDateTime.now());
        order.setQaPassedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        order.setQaFailedQuantity(submittedQty);
        order.setQaRemarks(reason);
        order.setRejectionReason("QA Failed: " + reason);
        order.setRejectedBy(qaInspector);
        order.setRejectedAt(LocalDateTime.now());
        order.setStatus(ProductionOrderStatus.IN_PROGRESS);
        productionOrderRepository.save(order);

        String historyMsg = "QA Inspection FAILED by " + qaInspector.getUsername() + " — zero stock stored; returned for rework: " + reason;
        recordHistory(order, ProductionOrderStatus.QUALITY_INSPECTION, ProductionOrderStatus.IN_PROGRESS, historyMsg, qaInspector);
        auditService.recordApproval(NOTIF_REF_PRODUCTION_ORDER, order.getId(), order.getProductionOrderNumber(),
                "QA_FAIL", ProductionOrderStatus.QUALITY_INSPECTION.name(), ProductionOrderStatus.IN_PROGRESS.name(), reason, qaInspector);

        notificationService.resolvePendingNotifications(NOTIF_REF_PRODUCTION_ORDER, order.getId(), "REJECTED");
        notificationService.notifyRoles(
                List.of(RoleName.PRODUCTION, RoleName.ADMIN, RoleName.MANAGER),
                "QA Inspection Failed — Rework Required",
                String.format("%s failed QA inspection by %s. Returned to IN_PROGRESS (zero stock added). Defect remarks: %s",
                        order.getProductionOrderNumber(), qaInspector.getUsername(), reason),
                "QA_FAILED",
                NOTIF_REF_PRODUCTION_ORDER,
                order.getId(),
                "REJECTED",
                qaInspector
        );

        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse approveCompletion(Long id) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.PENDING_APPROVAL) {
            throw new InvalidStatusTransitionException(
                    "Only PENDING_APPROVAL production orders can have completion approved. Current status: " + order.getStatus());
        }

        User approver = securityUtils.getCurrentUser();
        BigDecimal acceptedQty = order.getProducedQuantity();
        BigDecimal rejectedQty = order.getRejectedQuantity();
        boolean fullyAccepted = acceptedQty.compareTo(order.getPlannedQuantity()) >= 0;
        ProductionOrderStatus targetStatus = fullyAccepted ? ProductionOrderStatus.COMPLETED : ProductionOrderStatus.IN_PROGRESS;

        order.setStatus(targetStatus);
        order.setCompletionApprovedBy(approver);
        order.setCompletionApprovedAt(LocalDateTime.now());
        productionOrderRepository.save(order);

        // Return any unused raw materials back to warehouse stock if actualConsumed < issued
        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        for (ProductionMaterial pm : materials) {
            if (pm.getIssuedQuantity().compareTo(pm.getActualConsumedQuantity()) > 0
                    && pm.getReturnedQuantity().compareTo(BigDecimal.ZERO) == 0) {
                BigDecimal unused = pm.getIssuedQuantity().subtract(pm.getActualConsumedQuantity()).setScale(4, RoundingMode.HALF_UP);
                if (unused.compareTo(BigDecimal.ZERO) > 0) {
                    inventoryService.addStock(
                            pm.getRawMaterial(),
                            order.getWarehouse(),
                            unused,
                            StockTransactionType.STOCK_ADJUSTMENT,
                            StockReferenceType.PRODUCTION_ORDER,
                            order.getId(),
                            "Unused raw material returned from " + order.getProductionOrderNumber(),
                            approver);
                    pm.setReturnedQuantity(unused);
                    productionMaterialRepository.save(pm);
                }
            }
        }

        // Store ONLY accepted finished goods into warehouse inventory upon Manager/Admin approval
        if (acceptedQty.compareTo(BigDecimal.ZERO) > 0) {
            inventoryService.addStock(
                    order.getFinishedProduct(),
                    order.getWarehouse(),
                    acceptedQty,
                    StockTransactionType.PRODUCTION_IN,
                    StockReferenceType.PRODUCTION_ORDER,
                    order.getId(),
                    String.format("Production completion approved for %s by %s (Accepted: %s, Rejected: %s)",
                            order.getProductionOrderNumber(), approver.getUsername(), acceptedQty, rejectedQty),
                    approver);

            // Auto-reserve for linked Sales Order & notify Manager/Admin for Stage 5 Dispatch Approval when 100% ready
            mrpAutomationService.onProductionCompletionApproved(order, acceptedQty, approver);
        }

        BigDecimal remainingBalance = order.getPlannedQuantity().subtract(acceptedQty).max(BigDecimal.ZERO);
        String historyMsg = fullyAccepted
                ? String.format("Completion approved by %s — %s accepted units stored in inventory",
                        approver.getUsername(), acceptedQty.stripTrailingZeros().toPlainString())
                : String.format("Partial acceptance approved by %s (%s accepted, %s rejected; remaining balance: %s — order remains IN_PROGRESS)",
                        approver.getUsername(), acceptedQty.stripTrailingZeros().toPlainString(),
                        rejectedQty.stripTrailingZeros().toPlainString(), remainingBalance.stripTrailingZeros().toPlainString());

        recordHistory(order, ProductionOrderStatus.PENDING_APPROVAL, targetStatus, historyMsg, approver);
        auditService.recordApproval(NOTIF_REF_PRODUCTION_ORDER, order.getId(), order.getProductionOrderNumber(),
                "APPROVE_COMPLETION", ProductionOrderStatus.PENDING_APPROVAL.name(), targetStatus.name(), historyMsg, approver);

        notificationService.resolvePendingNotifications(NOTIF_REF_PRODUCTION_ORDER, order.getId(), "APPROVED");
        notificationService.notifyRoles(
                List.of(RoleName.PRODUCTION),
                "Production Completion Approved",
                String.format("%s approved by %s. %s accepted units of %s stored in %s.",
                        order.getProductionOrderNumber(), approver.getUsername(),
                        acceptedQty.stripTrailingZeros().toPlainString(),
                        order.getFinishedProduct().getName(), order.getWarehouse().getWarehouseCode()),
                "PRODUCTION_COMPLETION_APPROVED",
                NOTIF_REF_PRODUCTION_ORDER,
                order.getId(),
                "APPROVED",
                approver
        );

        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse rejectCompletion(Long id, RejectProductionRequest request) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() != ProductionOrderStatus.PENDING_APPROVAL) {
            throw new InvalidStatusTransitionException(
                    "Only PENDING_APPROVAL production orders can have completion rejected. Current status: " + order.getStatus());
        }

        User reviewer = securityUtils.getCurrentUser();
        String reason = request.getReason().trim();
        order.setStatus(ProductionOrderStatus.IN_PROGRESS);
        order.setRejectionReason(reason);
        order.setRejectedBy(reviewer);
        order.setRejectedAt(LocalDateTime.now());
        productionOrderRepository.save(order);

        recordHistory(order, ProductionOrderStatus.PENDING_APPROVAL, ProductionOrderStatus.IN_PROGRESS,
                "Completion rejected for rework by " + reviewer.getUsername() + ": " + reason, reviewer);

        notificationService.resolvePendingNotifications(NOTIF_REF_PRODUCTION_ORDER, order.getId(), "REJECTED");
        notificationService.notifyRoles(
                List.of(RoleName.PRODUCTION),
                "Production Completion Rejected — Rework Required",
                String.format("%s completion rejected by %s. Returned to IN_PROGRESS. Reason: %s",
                        order.getProductionOrderNumber(), reviewer.getUsername(), reason),
                "PRODUCTION_COMPLETION_REJECTED",
                NOTIF_REF_PRODUCTION_ORDER,
                order.getId(),
                "REJECTED",
                reviewer
        );

        return toResponse(findHeaderById(order.getId()), true);
    }

    @Transactional
    public ProductionOrderResponse cancel(Long id) {
        ProductionOrder order = lockOrder(id);
        if (order.getStatus() == ProductionOrderStatus.COMPLETED || order.getStatus() == ProductionOrderStatus.IN_PROGRESS) {
            throw new InvalidStatusTransitionException("Cannot cancel a production order that is IN_PROGRESS or COMPLETED");
        }
        if (order.getStatus() == ProductionOrderStatus.CANCELLED || order.getStatus() == ProductionOrderStatus.REJECTED) {
            throw new InvalidStatusTransitionException("Production order is already " + order.getStatus());
        }
        if (Boolean.TRUE.equals(order.getMaterialsIssued())) {
            throw new InvalidStatusTransitionException("Cannot cancel production order after raw materials have been issued");
        }

        User actor = securityUtils.getCurrentUser();
        releaseReservedMaterials(order);
        ProductionOrderStatus prev = order.getStatus();
        order.setStatus(ProductionOrderStatus.CANCELLED);
        productionOrderRepository.save(order);
        recordHistory(order, prev, ProductionOrderStatus.CANCELLED, "Production order cancelled (reserved raw materials released)", actor);
        notificationService.resolvePendingNotifications(NOTIF_REF_PRODUCTION_ORDER, order.getId(), "CANCELLED");
        return toResponse(findHeaderById(order.getId()), true);
    }

    /** Releases any raw materials currently reserved by a production order back to warehouse available stock. */
    private void releaseReservedMaterials(ProductionOrder order) {
        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        List<ProductionMaterial> sorted = materials.stream()
                .sorted(Comparator.comparing(pm -> pm.getRawMaterial().getId()))
                .toList();
        for (ProductionMaterial pm : sorted) {
            if (pm.getReservedQuantity() != null && pm.getReservedQuantity().compareTo(BigDecimal.ZERO) > 0) {
                inventoryService.releaseReservedStock(pm.getRawMaterial(), order.getWarehouse(), pm.getReservedQuantity());
                pm.setReservedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
                productionMaterialRepository.save(pm);
            }
        }
        order.setMaterialsReserved(false);
    }

    private void validateMaterialAvailability(ProductionOrder order, List<ProductionMaterial> materials) {
        List<String> shortages = new ArrayList<>();
        for (ProductionMaterial pm : materials) {
            BigDecimal available = inventoryService.getAvailableQuantity(pm.getRawMaterial().getId(), order.getWarehouse().getId());
            if (available.compareTo(pm.getPlannedQuantity()) < 0) {
                shortages.add(String.format("%s (Required: %s %s, Available: %s)",
                        pm.getRawMaterial().getName(), pm.getPlannedQuantity(), pm.getUnit().getSymbol(), available));
            }
        }
        if (!shortages.isEmpty()) {
            throw new InsufficientStockException("Insufficient raw materials in warehouse '"
                    + order.getWarehouse().getName() + "': " + String.join("; ", shortages));
        }
    }

    private void performMaterialIssuance(ProductionOrder order, User actor) {
        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        // Sort by raw material ID for deterministic locking order
        List<ProductionMaterial> sorted = materials.stream()
                .sorted(Comparator.comparing(pm -> pm.getRawMaterial().getId()))
                .toList();

        // Consume from reserved raw material stock when materials were pre-reserved; otherwise deduct available stock
        for (ProductionMaterial pm : sorted) {
            if (pm.getReservedQuantity().compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal fromReserved = pm.getReservedQuantity().min(pm.getPlannedQuantity()).setScale(4, RoundingMode.HALF_UP);
                inventoryService.consumeReservedStock(
                        pm.getRawMaterial(),
                        order.getWarehouse(),
                        fromReserved,
                        StockTransactionType.PRODUCTION_OUT,
                        StockReferenceType.PRODUCTION_ORDER,
                        order.getId(),
                        "Reserved material issued for Production Order " + order.getProductionOrderNumber(),
                        actor);
                BigDecimal remainder = pm.getPlannedQuantity().subtract(fromReserved).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
                if (remainder.compareTo(BigDecimal.ZERO) > 0) {
                    inventoryService.deductAvailableStock(
                            pm.getRawMaterial(),
                            order.getWarehouse(),
                            remainder,
                            StockTransactionType.PRODUCTION_OUT,
                            StockReferenceType.PRODUCTION_ORDER,
                            order.getId(),
                            "Additional material issued for Production Order " + order.getProductionOrderNumber(),
                            actor);
                }
                pm.setReservedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
            } else {
                inventoryService.deductAvailableStock(
                        pm.getRawMaterial(),
                        order.getWarehouse(),
                        pm.getPlannedQuantity(),
                        StockTransactionType.PRODUCTION_OUT,
                        StockReferenceType.PRODUCTION_ORDER,
                        order.getId(),
                        "Material issued for Production Order " + order.getProductionOrderNumber(),
                        actor);
            }
            pm.setIssuedQuantity(pm.getPlannedQuantity());
            pm.setActualConsumedQuantity(pm.getPlannedQuantity());
            productionMaterialRepository.save(pm);
        }

        order.setMaterialsIssued(true);
        order.setMaterialsReserved(false);
        productionOrderRepository.save(order);
    }

    private void applyActualConsumption(
            ProductionOrder order,
            List<MaterialConsumptionRequest.MaterialConsumptionItem> items,
            User actor) {

        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        Map<Long, ProductionMaterial> materialMap = materials.stream()
                .collect(Collectors.toMap(pm -> pm.getRawMaterial().getId(), Function.identity()));

        Set<Long> seenIds = new HashSet<>();
        List<MaterialConsumptionRequest.MaterialConsumptionItem> sortedReq = items.stream()
                .sorted(Comparator.comparing(MaterialConsumptionRequest.MaterialConsumptionItem::getRawMaterialId))
                .toList();

        for (MaterialConsumptionRequest.MaterialConsumptionItem reqItem : sortedReq) {
            if (!seenIds.add(reqItem.getRawMaterialId())) {
                throw new BadRequestException("Duplicate raw material ID in consumption request: " + reqItem.getRawMaterialId());
            }
            ProductionMaterial pm = materialMap.get(reqItem.getRawMaterialId());
            if (pm == null) {
                throw new BadRequestException("Raw material ID " + reqItem.getRawMaterialId()
                        + " is not part of production order " + order.getProductionOrderNumber());
            }

            BigDecimal newActual = reqItem.getActualConsumedQuantity().setScale(4, RoundingMode.HALF_UP);
            if (newActual.compareTo(pm.getIssuedQuantity()) > 0) {
                BigDecimal extraQty = newActual.subtract(pm.getIssuedQuantity()).setScale(4, RoundingMode.HALF_UP);
                inventoryService.deductAvailableStock(
                        pm.getRawMaterial(),
                        order.getWarehouse(),
                        extraQty,
                        StockTransactionType.PRODUCTION_OUT,
                        StockReferenceType.PRODUCTION_ORDER,
                        order.getId(),
                        "Additional material consumed for Production Order " + order.getProductionOrderNumber(),
                        actor);
                pm.setIssuedQuantity(newActual);
            }
            pm.setActualConsumedQuantity(newActual);
            productionMaterialRepository.save(pm);
        }
    }

    private void recordHistory(ProductionOrder order, ProductionOrderStatus fromStatus, ProductionOrderStatus toStatus, String remarks, User actor) {
        statusHistoryRepository.save(ProductionStatusHistory.builder()
                .productionOrder(order)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .remarks(remarks)
                .changedBy(actor)
                .changedAt(LocalDateTime.now())
                .build());
    }

    private ProductionOrder lockOrder(Long id) {
        return productionOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("ProductionOrder", "id", id));
    }

    private ProductionOrder findHeaderById(Long id) {
        return productionOrderRepository.findWithHeaderById(id)
                .orElseThrow(() -> new ResourceNotFoundException("ProductionOrder", "id", id));
    }

    public ProductionOrderResponse toResponse(ProductionOrder po, boolean includeDetails) {
        List<ProductionOrderResponse.ProductionMaterialResponse> materialResponses = null;
        List<ProductionOrderResponse.StatusHistoryResponse> historyResponses = null;
        List<String> linkedPoNumbers = null;
        List<String> linkedPrNumbers = null;
        Boolean allAvailable = null;

        if (includeDetails) {
            linkedPoNumbers = purchaseOrderRepository.findByProductionOrderIdOrderByIdDesc(po.getId()).stream()
                    .map(PurchaseOrder::getPoNumber)
                    .toList();
            linkedPrNumbers = purchaseRequisitionRepository.findByProductionOrderIdOrderByIdDesc(po.getId()).stream()
                    .map(PurchaseRequisition::getPrNumber)
                    .toList();
            List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(po.getId());
            boolean sufficient = true;
            List<ProductionOrderResponse.ProductionMaterialResponse> matList = new ArrayList<>();
            for (ProductionMaterial pm : materials) {
                BigDecimal available = inventoryService.getAvailableQuantity(pm.getRawMaterial().getId(), po.getWarehouse().getId());
                BigDecimal alreadyAllocated = pm.getReservedQuantity().add(pm.getIssuedQuantity());
                BigDecimal remainingToIssue = Boolean.TRUE.equals(po.getMaterialsIssued())
                        ? BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP)
                        : pm.getPlannedQuantity().subtract(alreadyAllocated).max(BigDecimal.ZERO);
                BigDecimal shortage = remainingToIssue.subtract(available).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
                if (shortage.compareTo(BigDecimal.ZERO) > 0) {
                    sufficient = false;
                }
                BigDecimal variance = pm.getActualConsumedQuantity().subtract(pm.getPlannedQuantity()).setScale(4, RoundingMode.HALF_UP);
                matList.add(ProductionOrderResponse.ProductionMaterialResponse.builder()
                        .id(pm.getId())
                        .rawMaterialId(pm.getRawMaterial().getId())
                        .rawMaterialCode(pm.getRawMaterial().getProductCode())
                        .rawMaterialName(pm.getRawMaterial().getName())
                        .unitSymbol(pm.getUnit().getSymbol())
                        .plannedQuantity(pm.getPlannedQuantity())
                        .reservedQuantity(pm.getReservedQuantity())
                        .wastagePercentage(pm.getWastagePercentage())
                        .issuedQuantity(pm.getIssuedQuantity())
                        .actualConsumedQuantity(pm.getActualConsumedQuantity())
                        .returnedQuantity(pm.getReturnedQuantity())
                        .varianceQuantity(variance)
                        .availableInWarehouse(available)
                        .shortageQuantity(shortage)
                        .build());
            }
            materialResponses = matList;
            allAvailable = sufficient;

            historyResponses = statusHistoryRepository.findByProductionOrderIdOrderByChangedAtAsc(po.getId()).stream()
                    .map(h -> ProductionOrderResponse.StatusHistoryResponse.builder()
                            .id(h.getId())
                            .fromStatus(h.getFromStatus())
                            .toStatus(h.getToStatus())
                            .remarks(h.getRemarks())
                            .changedByUsername(h.getChangedBy().getUsername())
                            .changedAt(h.getChangedAt())
                            .build())
                    .toList();
        }

        return ProductionOrderResponse.builder()
                .id(po.getId())
                .productionOrderNumber(po.getProductionOrderNumber())
                .finishedProductId(po.getFinishedProduct().getId())
                .finishedProductCode(po.getFinishedProduct().getProductCode())
                .finishedProductName(po.getFinishedProduct().getName())
                .finishedProductUnitSymbol(po.getFinishedProduct().getUnit().getSymbol())
                .bomId(po.getBom().getId())
                .bomCode(po.getBom().getBomCode())
                .bomVersion(po.getBom().getVersion())
                .warehouseId(po.getWarehouse().getId())
                .warehouseCode(po.getWarehouse().getWarehouseCode())
                .warehouseName(po.getWarehouse().getName())
                .salesOrderId(po.getSalesOrder() != null ? po.getSalesOrder().getId() : null)
                .soNumber(po.getSalesOrder() != null ? po.getSalesOrder().getSoNumber() : null)
                .plannedQuantity(po.getPlannedQuantity())
                .producedQuantity(po.getProducedQuantity())
                .rejectedQuantity(po.getRejectedQuantity())
                .productionDate(po.getProductionDate())
                .expectedCompletionDate(po.getExpectedCompletionDate())
                .status(po.getStatus())
                .materialsIssued(po.getMaterialsIssued())
                .materialsReserved(po.getMaterialsReserved())
                .allMaterialsAvailable(allAvailable)
                .productionLine(po.getProductionLine())
                .remarks(po.getRemarks())
                .completionRemarks(po.getCompletionRemarks())
                .rejectionReason(po.getRejectionReason())
                .createdByUsername(po.getCreatedBy().getUsername())
                .approvedByUsername(po.getApprovedBy() != null ? po.getApprovedBy().getUsername() : null)
                .approvedAt(po.getApprovedAt())
                .startedAt(po.getStartedAt())
                .rejectedByUsername(po.getRejectedBy() != null ? po.getRejectedBy().getUsername() : null)
                .rejectedAt(po.getRejectedAt())
                .completedAt(po.getCompletedAt())
                .completionApprovedByUsername(po.getCompletionApprovedBy() != null ? po.getCompletionApprovedBy().getUsername() : null)
                .completionApprovedAt(po.getCompletionApprovedAt())
                .qaStatus(po.getQaStatus())
                .qaInspectedByUsername(po.getQaInspectedBy() != null ? po.getQaInspectedBy().getUsername() : null)
                .qaInspectedAt(po.getQaInspectedAt())
                .qaPassedQuantity(po.getQaPassedQuantity())
                .qaFailedQuantity(po.getQaFailedQuantity())
                .qaRemarks(po.getQaRemarks())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .linkedPurchaseOrderNumbers(linkedPoNumbers)
                .linkedRequisitionNumbers(linkedPrNumbers)
                .materials(materialResponses)
                .statusHistory(historyResponses)
                .build();
    }
}
