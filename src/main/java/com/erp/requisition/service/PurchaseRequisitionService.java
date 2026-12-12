package com.erp.requisition.service;

import com.erp.audit.service.AuditService;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.ProductionOrderStatus;
import com.erp.common.enums.PurchaseOrderStatus;
import com.erp.common.enums.PurchaseRequisitionStatus;
import com.erp.common.enums.RoleName;
import com.erp.common.utils.DocumentNumberGenerator;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.InvalidStatusTransitionException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.inventory.service.InventoryService;
import com.erp.notification.service.NotificationService;
import com.erp.production.entity.ProductionMaterial;
import com.erp.production.entity.ProductionOrder;
import com.erp.production.entity.ProductionStatusHistory;
import com.erp.production.repository.ProductionMaterialRepository;
import com.erp.production.repository.ProductionOrderRepository;
import com.erp.production.repository.ProductionStatusHistoryRepository;
import com.erp.purchase.dto.PurchaseOrderResponse;
import com.erp.purchase.entity.PurchaseOrder;
import com.erp.purchase.entity.PurchaseOrderItem;
import com.erp.purchase.repository.PurchaseOrderRepository;
import com.erp.purchase.service.PurchaseOrderService;
import com.erp.requisition.dto.ConvertPrToPoRequest;
import com.erp.requisition.dto.PurchaseRequisitionResponse;
import com.erp.requisition.dto.RequisitionReviewRequest;
import com.erp.requisition.entity.PurchaseRequisition;
import com.erp.requisition.entity.PurchaseRequisitionItem;
import com.erp.requisition.repository.PurchaseRequisitionRepository;
import com.erp.security.SecurityUtils;
import com.erp.supplier.entity.Supplier;
import com.erp.supplier.repository.SupplierRepository;
import com.erp.supplier.service.SupplierService;
import com.erp.user.entity.User;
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
 * Manages Purchase Requisitions (PR) — Stage 3 of the 6-Stage Manufacturing Workflow.
 *
 * How a Purchase Requisition flows:
 * 1. Production Team detects raw material shortage -> generates PR (status: PENDING_APPROVAL).
 * 2. Manager/Admin reviews PR in popup -> Approve, Request Modification, or Reject.
 * 3. Once APPROVED, Manager/Admin converts the PR into one or more Supplier Purchase Orders (PO).
 * 4. Ordered quantities can never exceed the approved shortage quantity on the PR.
 */
@Service
@RequiredArgsConstructor
public class PurchaseRequisitionService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final String REF_PR = "PURCHASE_REQUISITION";
    private static final String REF_PO = "PURCHASE_ORDER";

    private final PurchaseRequisitionRepository prRepository;
    private final ProductionOrderRepository productionOrderRepository;
    private final ProductionMaterialRepository productionMaterialRepository;
    private final ProductionStatusHistoryRepository productionStatusHistoryRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderService purchaseOrderService;
    private final SupplierRepository supplierRepository;
    private final SupplierService supplierService;
    private final InventoryService inventoryService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public PageResponse<PurchaseRequisitionResponse> list(
            PurchaseRequisitionStatus status, Long productionOrderId, String search,
            int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<PurchaseRequisitionResponse> res = prRepository
                .search(status, productionOrderId, search, pageable)
                .map(pr -> toResponse(pr, false));
        return PageResponse.from(res);
    }

    @Transactional(readOnly = true)
    public PurchaseRequisitionResponse getById(Long id) {
        PurchaseRequisition pr = prRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseRequisition", "id", id));
        return toResponse(pr, true);
    }

    /**
     * Stage 2 Case B: Generate a Purchase Requisition strictly for raw material shortages of a Production Order.
     * Prevents duplicate pending PRs for the same production order.
     */
    @Transactional
    public PurchaseRequisitionResponse createForProductionShortage(Long productionOrderId, String remarks) {
        ProductionOrder order = productionOrderRepository.findByIdForUpdate(productionOrderId)
                .orElseThrow(() -> new ResourceNotFoundException("ProductionOrder", "id", productionOrderId));

        if (order.getStatus() == ProductionOrderStatus.COMPLETED
                || order.getStatus() == ProductionOrderStatus.CANCELLED
                || order.getStatus() == ProductionOrderStatus.REJECTED) {
            throw new InvalidStatusTransitionException(
                    "Cannot create purchase requisition for production order in status: " + order.getStatus());
        }

        List<PurchaseRequisition> existingPending = prRepository.findByProductionOrderIdAndStatusIn(
                order.getId(), List.of(PurchaseRequisitionStatus.PENDING_APPROVAL, PurchaseRequisitionStatus.APPROVED));
        if (!existingPending.isEmpty()) {
            throw new BadRequestException("An active Purchase Requisition ("
                    + existingPending.get(0).getPrNumber() + ") already exists for " + order.getProductionOrderNumber());
        }

        List<ProductionMaterial> materials = productionMaterialRepository.findByProductionOrderIdOrderByIdAsc(order.getId());
        // Sort by rawMaterialId to prevent lock deadlocks when reserving partial stock
        List<ProductionMaterial> sortedMaterials = materials.stream()
                .sorted(Comparator.comparing(m -> m.getRawMaterial().getId()))
                .toList();

        // First verify at least one material has a net shortage before locking/reserving stock
        boolean hasAnyShortage = false;
        for (ProductionMaterial mat : sortedMaterials) {
            BigDecimal alreadyAllocated = mat.getReservedQuantity().add(mat.getIssuedQuantity());
            BigDecimal remainingRequired = mat.getPlannedQuantity().subtract(alreadyAllocated).max(BigDecimal.ZERO);
            if (remainingRequired.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal avail = inventoryService.getAvailableQuantity(mat.getRawMaterial().getId(), order.getWarehouse().getId());
            if (remainingRequired.subtract(avail).compareTo(BigDecimal.ZERO) > 0) {
                hasAnyShortage = true;
                break;
            }
        }
        if (!hasAnyShortage) {
            throw new BadRequestException("All raw materials for " + order.getProductionOrderNumber()
                    + " are already available in stock. Reserve raw materials directly instead of raising a Purchase Requisition.");
        }

        List<Supplier> activeSuppliers = supplierRepository.findByActiveTrueOrderByIdAsc();
        Supplier defaultSupplier = activeSuppliers.isEmpty() ? null : activeSuppliers.get(0);

        User actor = securityUtils.getCurrentUser();
        PurchaseRequisition pr = PurchaseRequisition.builder()
                .prNumber(DocumentNumberGenerator.generate("PR"))
                .productionOrder(order)
                .salesOrder(order.getSalesOrder())
                .warehouse(order.getWarehouse())
                .status(PurchaseRequisitionStatus.PENDING_APPROVAL)
                .requiredByDate(order.getExpectedCompletionDate() != null
                        ? order.getExpectedCompletionDate()
                        : LocalDate.now().plusDays(3))
                .remarks((remarks != null && !remarks.isBlank())
                        ? remarks.trim()
                        : "Raw material shortage requisition for " + order.getProductionOrderNumber()
                        + (order.getSalesOrder() != null ? " / " + order.getSalesOrder().getSoNumber() : ""))
                .requestedBy(actor)
                .requestedAt(LocalDateTime.now())
                .build();

        BigDecimal estimatedTotal = BigDecimal.ZERO;
        int shortageCount = 0;

        for (ProductionMaterial mat : sortedMaterials) {
            BigDecimal alreadyAllocated = mat.getReservedQuantity().add(mat.getIssuedQuantity());
            BigDecimal remainingRequired = mat.getPlannedQuantity().subtract(alreadyAllocated)
                    .max(BigDecimal.ZERO)
                    .setScale(4, RoundingMode.HALF_UP);
            if (remainingRequired.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            // Reserve whatever free stock is currently available for this Production Order so other orders cannot steal it
            BigDecimal reservedNow = inventoryService.reserveAvailableUpTo(
                    mat.getRawMaterial(), order.getWarehouse(), remainingRequired);
            if (reservedNow.compareTo(BigDecimal.ZERO) > 0) {
                mat.setReservedQuantity(mat.getReservedQuantity().add(reservedNow).setScale(4, RoundingMode.HALF_UP));
                productionMaterialRepository.save(mat);
            }

            BigDecimal shortage = remainingRequired.subtract(reservedNow)
                    .max(BigDecimal.ZERO)
                    .setScale(4, RoundingMode.HALF_UP);
            if (shortage.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            BigDecimal unitPrice = mat.getRawMaterial().getCostPrice() != null
                    ? mat.getRawMaterial().getCostPrice().setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = shortage.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
            estimatedTotal = estimatedTotal.add(lineTotal);
            shortageCount++;

            pr.addItem(PurchaseRequisitionItem.builder()
                    .rawMaterial(mat.getRawMaterial())
                    .unit(mat.getUnit())
                    .requiredQuantity(remainingRequired)
                    .availableQuantity(reservedNow)
                    .shortageQuantity(shortage)
                    .approvedQuantity(shortage)
                    .orderedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .estimatedUnitPrice(unitPrice)
                    .estimatedLineTotal(lineTotal)
                    .suggestedSupplier(defaultSupplier)
                    .build());
        }

        if (shortageCount == 0) {
            // Concurrent GRN replenishment made all stock available and we just reserved 100% of it
            ProductionOrderStatus prev = order.getStatus();
            order.setMaterialsReserved(true);
            order.setStatus(ProductionOrderStatus.MATERIALS_RESERVED);
            productionOrderRepository.save(order);
            productionStatusHistoryRepository.save(ProductionStatusHistory.builder()
                    .productionOrder(order)
                    .fromStatus(prev)
                    .toStatus(ProductionOrderStatus.MATERIALS_RESERVED)
                    .remarks("All raw materials became available and were reserved — no PR needed")
                    .changedBy(actor)
                    .changedAt(LocalDateTime.now())
                    .build());
            throw new BadRequestException("All raw materials for " + order.getProductionOrderNumber()
                    + " are now available and have been reserved. No purchase requisition needed.");
        }

        pr.setEstimatedTotal(estimatedTotal.setScale(2, RoundingMode.HALF_UP));
        PurchaseRequisition savedPr = prRepository.saveAndFlush(pr);

        ProductionOrderStatus prevStatus = order.getStatus();
        order.setStatus(ProductionOrderStatus.WAITING_PURCHASE);
        productionOrderRepository.save(order);
        productionStatusHistoryRepository.save(ProductionStatusHistory.builder()
                .productionOrder(order)
                .fromStatus(prevStatus)
                .toStatus(ProductionOrderStatus.WAITING_PURCHASE)
                .remarks("Purchase Requisition " + savedPr.getPrNumber() + " submitted for " + shortageCount + " short raw material(s)")
                .changedBy(actor)
                .changedAt(LocalDateTime.now())
                .build());

        auditService.log("PURCHASING", "CREATE_PR", REF_PR, savedPr.getId(), savedPr.getPrNumber(),
                String.format("Created PR for %s (%d short materials, est. total %s)",
                        order.getProductionOrderNumber(), shortageCount, savedPr.getEstimatedTotal()),
                actor);

        String soTag = order.getSalesOrder() != null ? " (SO: " + order.getSalesOrder().getSoNumber() + ")" : "";
        notificationService.notifyRoles(
                List.of(RoleName.ADMIN, RoleName.MANAGER),
                "Purchase Requisition Approval Required",
                String.format("%s submitted for %s%s — %d raw material(s) short (Est. Total: %s). Review & approve to issue Purchase Order.",
                        savedPr.getPrNumber(), order.getProductionOrderNumber(), soTag, shortageCount, savedPr.getEstimatedTotal()),
                "PURCHASE_REQUISITION_APPROVAL_REQUIRED",
                REF_PR,
                savedPr.getId(),
                "PENDING",
                actor
        );

        return getById(savedPr.getId());
    }

    @Transactional
    public PurchaseRequisitionResponse approve(Long id, RequisitionReviewRequest request) {
        PurchaseRequisition pr = prRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseRequisition", "id", id));

        if (pr.getStatus() != PurchaseRequisitionStatus.PENDING_APPROVAL
                && pr.getStatus() != PurchaseRequisitionStatus.DRAFT) {
            throw new InvalidStatusTransitionException(
                    "Only PENDING_APPROVAL or DRAFT requisitions can be approved. Current status: " + pr.getStatus());
        }

        User approver = securityUtils.getCurrentUser();
        PurchaseRequisitionStatus prev = pr.getStatus();
        String remarks = (request != null && request.getRemarks() != null) ? request.getRemarks().trim() : null;

        pr.setStatus(PurchaseRequisitionStatus.APPROVED);
        pr.setReviewedBy(approver);
        pr.setReviewedAt(LocalDateTime.now());
        pr.setReviewRemarks(remarks);
        prRepository.save(pr);

        notificationService.resolvePendingNotifications(REF_PR, pr.getId(), "APPROVED");
        auditService.recordApproval(REF_PR, pr.getId(), pr.getPrNumber(), "APPROVE_PR",
                prev.name(), PurchaseRequisitionStatus.APPROVED.name(), remarks, approver);

        notificationService.notifyRoles(
                List.of(RoleName.ADMIN, RoleName.MANAGER),
                "Purchase Requisition Approved — Create PO",
                String.format("%s approved by %s%s. Manager/Admin can now issue Purchase Order(s).",
                        pr.getPrNumber(), approver.getUsername(),
                        pr.getProductionOrder() != null ? " for " + pr.getProductionOrder().getProductionOrderNumber() : ""),
                "PURCHASE_REQUISITION_APPROVED",
                REF_PR,
                pr.getId(),
                "APPROVED",
                approver
        );

        return getById(pr.getId());
    }

    @Transactional
    public PurchaseRequisitionResponse reject(Long id, RequisitionReviewRequest request) {
        if (request == null || request.getRemarks() == null || request.getRemarks().isBlank()) {
            throw new BadRequestException("A mandatory reason is required to reject a Purchase Requisition");
        }
        PurchaseRequisition pr = prRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseRequisition", "id", id));

        if (pr.getStatus() != PurchaseRequisitionStatus.PENDING_APPROVAL
                && pr.getStatus() != PurchaseRequisitionStatus.DRAFT) {
            throw new InvalidStatusTransitionException(
                    "Only PENDING_APPROVAL or DRAFT requisitions can be rejected. Current status: " + pr.getStatus());
        }

        User reviewer = securityUtils.getCurrentUser();
        PurchaseRequisitionStatus prev = pr.getStatus();
        String reason = request.getRemarks().trim();

        pr.setStatus(PurchaseRequisitionStatus.REJECTED);
        pr.setReviewedBy(reviewer);
        pr.setReviewedAt(LocalDateTime.now());
        pr.setReviewRemarks(reason);
        prRepository.save(pr);

        // Return linked production order from WAITING_PURCHASE back to MATERIAL_SHORTAGE so Production can re-check or resubmit
        if (pr.getProductionOrder() != null && pr.getProductionOrder().getStatus() == ProductionOrderStatus.WAITING_PURCHASE) {
            ProductionOrder linkedOrder = pr.getProductionOrder();
            linkedOrder.setStatus(ProductionOrderStatus.MATERIAL_SHORTAGE);
            productionOrderRepository.save(linkedOrder);
            productionStatusHistoryRepository.save(ProductionStatusHistory.builder()
                    .productionOrder(linkedOrder)
                    .fromStatus(ProductionOrderStatus.WAITING_PURCHASE)
                    .toStatus(ProductionOrderStatus.MATERIAL_SHORTAGE)
                    .remarks("Purchase Requisition " + pr.getPrNumber() + " rejected: " + reason)
                    .changedBy(reviewer)
                    .changedAt(LocalDateTime.now())
                    .build());
        }

        notificationService.resolvePendingNotifications(REF_PR, pr.getId(), "REJECTED");
        auditService.recordApproval(REF_PR, pr.getId(), pr.getPrNumber(), "REJECT_PR",
                prev.name(), PurchaseRequisitionStatus.REJECTED.name(), reason, reviewer);

        if (pr.getRequestedBy() != null && !pr.getRequestedBy().getId().equals(reviewer.getId())) {
            notificationService.notifyUser(
                    pr.getRequestedBy(),
                    "Purchase Requisition Rejected",
                    String.format("%s was rejected by %s. Reason: %s", pr.getPrNumber(), reviewer.getUsername(), reason),
                    "PURCHASE_REQUISITION_REJECTED",
                    REF_PR,
                    pr.getId(),
                    "REJECTED",
                    reviewer
            );
        }

        return getById(pr.getId());
    }

    @Transactional
    public PurchaseRequisitionResponse requestModification(Long id, RequisitionReviewRequest request) {
        if (request == null || request.getRemarks() == null || request.getRemarks().isBlank()) {
            throw new BadRequestException("Please provide modification remarks");
        }
        PurchaseRequisition pr = prRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseRequisition", "id", id));

        if (pr.getStatus() != PurchaseRequisitionStatus.PENDING_APPROVAL) {
            throw new InvalidStatusTransitionException(
                    "Only PENDING_APPROVAL requisitions can be returned for modification. Current status: " + pr.getStatus());
        }

        User reviewer = securityUtils.getCurrentUser();
        String remarks = request.getRemarks().trim();
        pr.setStatus(PurchaseRequisitionStatus.DRAFT);
        pr.setReviewedBy(reviewer);
        pr.setReviewedAt(LocalDateTime.now());
        pr.setReviewRemarks(remarks);
        prRepository.save(pr);

        notificationService.resolvePendingNotifications(REF_PR, pr.getId(), "INFO");
        auditService.recordApproval(REF_PR, pr.getId(), pr.getPrNumber(), "REQUEST_MODIFICATION_PR",
                PurchaseRequisitionStatus.PENDING_APPROVAL.name(), PurchaseRequisitionStatus.DRAFT.name(), remarks, reviewer);

        if (pr.getRequestedBy() != null) {
            notificationService.notifyUser(
                    pr.getRequestedBy(),
                    "Purchase Requisition Modification Requested",
                    String.format("%s returned by %s for modification: %s", pr.getPrNumber(), reviewer.getUsername(), remarks),
                    "PURCHASE_REQUISITION_MODIFICATION",
                    REF_PR,
                    pr.getId(),
                    "INFO",
                    reviewer
            );
        }

        return getById(pr.getId());
    }

    /**
     * Stage 3 Step 2: Procurement converts an APPROVED Purchase Requisition into a Purchase Order.
     * Enforces: PO item quantities CANNOT exceed remaining approved requisition quantities.
     */
    @Transactional
    public PurchaseOrderResponse convertToPurchaseOrder(Long prId, ConvertPrToPoRequest request) {
        PurchaseRequisition pr = prRepository.findByIdForUpdate(prId)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseRequisition", "id", prId));

        if (pr.getStatus() != PurchaseRequisitionStatus.APPROVED) {
            throw new InvalidStatusTransitionException(
                    "Purchase Orders can only be created from APPROVED requisitions. Current status: " + pr.getStatus());
        }

        Supplier supplier = supplierService.findEntity(request.getSupplierId());
        if (!Boolean.TRUE.equals(supplier.getActive())) {
            throw new BadRequestException("Cannot create PO for inactive supplier: " + supplier.getName());
        }

        Map<Long, PurchaseRequisitionItem> itemMap = pr.getItems().stream()
                .collect(Collectors.toMap(PurchaseRequisitionItem::getId, Function.identity()));

        User actor = securityUtils.getCurrentUser();
        LocalDate orderDate = request.getOrderDate() != null ? request.getOrderDate() : LocalDate.now();
        LocalDate expectedDate = request.getExpectedDeliveryDate() != null
                ? request.getExpectedDeliveryDate()
                : (pr.getRequiredByDate() != null ? pr.getRequiredByDate() : orderDate.plusDays(3));

        if (expectedDate.isBefore(orderDate)) {
            throw new BadRequestException("Expected delivery date cannot be before order date");
        }

        // Since the PR is already Manager/Admin approved, PO can go straight to APPROVED (or PENDING if requested)
        PurchaseOrderStatus poStatus = Boolean.FALSE.equals(request.getSubmitImmediately())
                ? PurchaseOrderStatus.PENDING
                : PurchaseOrderStatus.APPROVED;

        PurchaseOrder po = PurchaseOrder.builder()
                .poNumber(DocumentNumberGenerator.generate("PO"))
                .supplier(supplier)
                .purchaseRequisition(pr)
                .productionOrder(pr.getProductionOrder())
                .salesOrder(pr.getSalesOrder())
                .targetWarehouse(pr.getWarehouse())
                .orderDate(orderDate)
                .expectedDeliveryDate(expectedDate)
                .status(poStatus)
                .remarks((request.getRemarks() != null && !request.getRemarks().isBlank())
                        ? request.getRemarks().trim()
                        : "Issued from approved Purchase Requisition " + pr.getPrNumber())
                .createdBy(actor)
                .approvedBy(poStatus == PurchaseOrderStatus.APPROVED ? pr.getReviewedBy() : null)
                .approvedAt(poStatus == PurchaseOrderStatus.APPROVED ? LocalDateTime.now() : null)
                .build();

        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;
        Set<Long> seenIds = new HashSet<>();

        for (ConvertPrToPoRequest.ConvertItemRequest reqItem : request.getItems()) {
            if (!seenIds.add(reqItem.getRequisitionItemId())) {
                throw new BadRequestException("Duplicate requisition item ID: " + reqItem.getRequisitionItemId());
            }
            PurchaseRequisitionItem prItem = itemMap.get(reqItem.getRequisitionItemId());
            if (prItem == null) {
                throw new BadRequestException("Requisition item " + reqItem.getRequisitionItemId()
                        + " does not belong to " + pr.getPrNumber());
            }

            BigDecimal remaining = prItem.getApprovedQuantity().subtract(prItem.getOrderedQuantity())
                    .setScale(4, RoundingMode.HALF_UP);
            BigDecimal qty = reqItem.getOrderedQuantity().setScale(4, RoundingMode.HALF_UP);
            if (qty.compareTo(remaining) > 0) {
                throw new BadRequestException(String.format(
                        "PO quantity (%s) for '%s' exceeds remaining approved requisition quantity (%s)",
                        qty, prItem.getRawMaterial().getName(), remaining));
            }

            BigDecimal unitPrice = reqItem.getUnitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal taxPct = reqItem.getTaxPercentage() != null
                    ? reqItem.getTaxPercentage().setScale(2, RoundingMode.HALF_UP)
                    : new BigDecimal("18.00");

            BigDecimal lineBase = qty.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTax = lineBase.multiply(taxPct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = lineBase.add(lineTax).setScale(2, RoundingMode.HALF_UP);

            subtotal = subtotal.add(lineBase);
            totalTax = totalTax.add(lineTax);

            po.addItem(PurchaseOrderItem.builder()
                    .product(prItem.getRawMaterial())
                    .orderedQuantity(qty)
                    .receivedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .pendingQuantity(qty)
                    .unitPrice(unitPrice)
                    .taxPercentage(taxPct)
                    .lineTotal(lineTotal)
                    .build());

            prItem.setOrderedQuantity(prItem.getOrderedQuantity().add(qty).setScale(4, RoundingMode.HALF_UP));
        }

        po.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        po.setTaxAmount(totalTax.setScale(2, RoundingMode.HALF_UP));
        po.setGrandTotal(subtotal.add(totalTax).setScale(2, RoundingMode.HALF_UP));

        PurchaseOrder savedPo = purchaseOrderRepository.saveAndFlush(po);

        boolean fullyConverted = pr.getItems().stream()
                .allMatch(i -> i.getOrderedQuantity().compareTo(i.getApprovedQuantity()) >= 0);
        if (fullyConverted) {
            pr.setStatus(PurchaseRequisitionStatus.CONVERTED_TO_PO);
        }
        prRepository.save(pr);

        auditService.log("PURCHASING", "CONVERT_PR_TO_PO", REF_PO, savedPo.getId(), savedPo.getPoNumber(),
                String.format("Created %s from %s for supplier %s (Total: %s)",
                        savedPo.getPoNumber(), pr.getPrNumber(), supplier.getName(), savedPo.getGrandTotal()),
                actor);

        notificationService.notifyRoles(
                List.of(RoleName.WAREHOUSE),
                "Purchase Order Issued for Raw Materials",
                String.format("%s issued to %s from %s (Total: %s). Pending warehouse GRN receipt.",
                        savedPo.getPoNumber(), supplier.getName(), pr.getPrNumber(), savedPo.getGrandTotal()),
                "PURCHASE_ORDER_CREATED",
                REF_PO,
                savedPo.getId(),
                "INFO",
                actor
        );

        return purchaseOrderService.getById(savedPo.getId());
    }

    private PurchaseRequisitionResponse toResponse(PurchaseRequisition pr, boolean includeDetails) {
        List<PurchaseRequisitionResponse.ItemResponse> items = includeDetails
                ? pr.getItems().stream().map(i -> {
                    BigDecimal rem = i.getApprovedQuantity().subtract(i.getOrderedQuantity())
                            .max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
                    return PurchaseRequisitionResponse.ItemResponse.builder()
                            .id(i.getId())
                            .rawMaterialId(i.getRawMaterial().getId())
                            .rawMaterialCode(i.getRawMaterial().getProductCode())
                            .rawMaterialName(i.getRawMaterial().getName())
                            .unitSymbol(i.getUnit().getSymbol())
                            .requiredQuantity(i.getRequiredQuantity())
                            .availableQuantity(i.getAvailableQuantity())
                            .shortageQuantity(i.getShortageQuantity())
                            .approvedQuantity(i.getApprovedQuantity())
                            .orderedQuantity(i.getOrderedQuantity())
                            .remainingQuantity(rem)
                            .estimatedUnitPrice(i.getEstimatedUnitPrice())
                            .estimatedLineTotal(i.getEstimatedLineTotal())
                            .suggestedSupplierId(i.getSuggestedSupplier() != null ? i.getSuggestedSupplier().getId() : null)
                            .suggestedSupplierName(i.getSuggestedSupplier() != null ? i.getSuggestedSupplier().getName() : null)
                            .build();
                }).toList()
                : null;

        List<PurchaseRequisitionResponse.SuggestedSupplierDto> suppliers = includeDetails
                ? supplierRepository.findByActiveTrueOrderByIdAsc().stream()
                        .map(s -> PurchaseRequisitionResponse.SuggestedSupplierDto.builder()
                                .id(s.getId())
                                .supplierCode(s.getSupplierCode())
                                .name(s.getName())
                                .phone(s.getPhone())
                                .build())
                        .toList()
                : null;

        List<String> linkedPos = includeDetails
                ? purchaseOrderRepository.findByPurchaseRequisitionIdOrderByIdDesc(pr.getId()).stream()
                        .map(PurchaseOrder::getPoNumber)
                        .toList()
                : null;

        return PurchaseRequisitionResponse.builder()
                .id(pr.getId())
                .prNumber(pr.getPrNumber())
                .productionOrderId(pr.getProductionOrder() != null ? pr.getProductionOrder().getId() : null)
                .productionOrderNumber(pr.getProductionOrder() != null ? pr.getProductionOrder().getProductionOrderNumber() : null)
                .salesOrderId(pr.getSalesOrder() != null ? pr.getSalesOrder().getId() : null)
                .salesOrderNumber(pr.getSalesOrder() != null ? pr.getSalesOrder().getSoNumber() : null)
                .warehouseId(pr.getWarehouse().getId())
                .warehouseCode(pr.getWarehouse().getWarehouseCode())
                .warehouseName(pr.getWarehouse().getName())
                .status(pr.getStatus())
                .requiredByDate(pr.getRequiredByDate())
                .estimatedTotal(pr.getEstimatedTotal())
                .remarks(pr.getRemarks())
                .requestedByUsername(pr.getRequestedBy().getUsername())
                .requestedAt(pr.getRequestedAt())
                .reviewedByUsername(pr.getReviewedBy() != null ? pr.getReviewedBy().getUsername() : null)
                .reviewedAt(pr.getReviewedAt())
                .reviewRemarks(pr.getReviewRemarks())
                .linkedPurchaseOrderNumbers(linkedPos)
                .availableSuppliers(suppliers)
                .items(items)
                .createdAt(pr.getCreatedAt())
                .build();
    }
}
