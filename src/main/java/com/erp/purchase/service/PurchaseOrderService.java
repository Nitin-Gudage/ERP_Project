package com.erp.purchase.service;

import com.erp.audit.service.AuditService;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.PurchaseOrderStatus;
import com.erp.common.enums.RoleName;
import com.erp.common.enums.StockReferenceType;
import com.erp.common.enums.StockTransactionType;
import com.erp.common.utils.DocumentNumberGenerator;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.InvalidStatusTransitionException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.inventory.service.InventoryService;
import com.erp.mrp.service.MrpAutomationService;
import com.erp.notification.service.NotificationService;
import com.erp.product.entity.Product;
import com.erp.product.service.ProductService;
import com.erp.purchase.dto.*;
import com.erp.purchase.entity.*;
import com.erp.purchase.repository.GoodsReceiptRepository;
import com.erp.purchase.repository.PurchaseOrderRepository;
import com.erp.security.SecurityUtils;
import com.erp.supplier.entity.Supplier;
import com.erp.supplier.service.SupplierService;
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
 * Manages Supplier Purchase Orders (PO) and Quality-Inspected Goods Receipt Notes (GRN).
 *
 * Lifecycle of a Purchase Order:
 * 1. DRAFT / PENDING  -> Created manually or converted from an approved Purchase Requisition (PR).
 * 2. APPROVED         -> Approved by Manager/Admin; Warehouse can now receive supplier deliveries.
 * 3. PARTIALLY_RECEIVED / RECEIVED -> Warehouse posts GRN with Accepted, Rejected, and Damaged counts.
 *                        Only Accepted quantity is added to warehouse stock; Production is notified.
 * 4. CANCELLED        -> Allowed only before any goods have been received.
 */
@Service
@RequiredArgsConstructor
public class PurchaseOrderService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    /** Helper: rounds a decimal quantity to 4 decimal places. */
    private static BigDecimal scale4(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    /** Helper: returns value rounded to 4 decimals, or 0.0000 if null. */
    private static BigDecimal scale4OrZero(BigDecimal value) {
        return value != null ? scale4(value) : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
    }

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final GoodsReceiptRepository goodsReceiptRepository;
    private final SupplierService supplierService;
    private final ProductService productService;
    private final WarehouseService warehouseService;
    private final InventoryService inventoryService;
    private final MrpAutomationService mrpAutomationService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderResponse> getPurchaseOrders(
            Long supplierId, PurchaseOrderStatus status, LocalDate fromDate, LocalDate toDate,
            String search, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<PurchaseOrderResponse> result = purchaseOrderRepository
                .search(supplierId, status, fromDate, toDate, search, pageable)
                .map(po -> toResponse(po, false));
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse getById(Long id) {
        return toResponse(findWithDetails(id), true);
    }

    @Transactional
    public PurchaseOrderResponse create(PurchaseOrderRequest request) {
        Supplier supplier = supplierService.findEntity(request.getSupplierId());
        if (!Boolean.TRUE.equals(supplier.getActive())) {
            throw new BadRequestException("Cannot create purchase order for inactive supplier: " + supplier.getName());
        }
        validateDates(request.getOrderDate(), request.getExpectedDeliveryDate());

        User currentUser = securityUtils.getCurrentUser();
        PurchaseOrderStatus initialStatus = Boolean.TRUE.equals(request.getSubmitForApproval())
                ? PurchaseOrderStatus.PENDING
                : PurchaseOrderStatus.DRAFT;

        PurchaseOrder po = PurchaseOrder.builder()
                .poNumber(DocumentNumberGenerator.generate("PO"))
                .supplier(supplier)
                .orderDate(request.getOrderDate())
                .expectedDeliveryDate(request.getExpectedDeliveryDate())
                .status(initialStatus)
                .remarks(request.getRemarks())
                .createdBy(currentUser)
                .build();

        populateItemsAndTotals(po, request.getItems());
        PurchaseOrder saved = purchaseOrderRepository.save(po);
        return toResponse(findWithDetails(saved.getId()), true);
    }

    @Transactional
    public PurchaseOrderResponse update(Long id, PurchaseOrderRequest request) {
        PurchaseOrder po = findWithDetails(id);
        if (po.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw new InvalidStatusTransitionException("Only DRAFT purchase orders can be updated. Current status: " + po.getStatus());
        }

        Supplier supplier = supplierService.findEntity(request.getSupplierId());
        if (!Boolean.TRUE.equals(supplier.getActive())) {
            throw new BadRequestException("Cannot assign an inactive supplier: " + supplier.getName());
        }
        validateDates(request.getOrderDate(), request.getExpectedDeliveryDate());

        po.setSupplier(supplier);
        po.setOrderDate(request.getOrderDate());
        po.setExpectedDeliveryDate(request.getExpectedDeliveryDate());
        po.setRemarks(request.getRemarks());
        if (Boolean.TRUE.equals(request.getSubmitForApproval())) {
            po.setStatus(PurchaseOrderStatus.PENDING);
        }

        po.clearItems();
        purchaseOrderRepository.flush();
        populateItemsAndTotals(po, request.getItems());

        PurchaseOrder saved = purchaseOrderRepository.save(po);
        return toResponse(findWithDetails(saved.getId()), true);
    }

    @Transactional
    public PurchaseOrderResponse submit(Long id) {
        PurchaseOrder po = findWithDetails(id);
        if (po.getStatus() != PurchaseOrderStatus.DRAFT) {
            throw new InvalidStatusTransitionException("Only DRAFT purchase orders can be submitted. Current status: " + po.getStatus());
        }
        po.setStatus(PurchaseOrderStatus.PENDING);
        return toResponse(purchaseOrderRepository.save(po), true);
    }

    @Transactional
    public PurchaseOrderResponse approve(Long id) {
        PurchaseOrder po = findWithDetails(id);
        if (po.getStatus() != PurchaseOrderStatus.DRAFT && po.getStatus() != PurchaseOrderStatus.PENDING) {
            throw new InvalidStatusTransitionException(
                    "Only DRAFT or PENDING purchase orders can be approved. Current status: " + po.getStatus());
        }
        User approver = securityUtils.getCurrentUser();
        po.setStatus(PurchaseOrderStatus.APPROVED);
        po.setApprovedBy(approver);
        po.setApprovedAt(LocalDateTime.now());
        PurchaseOrder saved = purchaseOrderRepository.save(po);

        notificationService.notifyRoles(
                List.of(RoleName.WAREHOUSE),
                "Purchase Order Approved — Ready for GRN Receipt",
                String.format("%s (%s, Total: %s) approved by %s. Ready for warehouse GRN receipt.",
                        saved.getPoNumber(), saved.getSupplier().getName(), saved.getGrandTotal(), approver.getUsername()),
                "PURCHASE_ORDER_CREATED",
                "PURCHASE_ORDER",
                saved.getId(),
                "INFO",
                approver
        );
        return toResponse(saved, true);
    }

    @Transactional
    public PurchaseOrderResponse cancel(Long id) {
        PurchaseOrder po = findWithDetails(id);
        if (po.getStatus() == PurchaseOrderStatus.PARTIALLY_RECEIVED || po.getStatus() == PurchaseOrderStatus.RECEIVED) {
            throw new InvalidStatusTransitionException("Cannot cancel a purchase order that has already received goods");
        }
        if (po.getStatus() == PurchaseOrderStatus.CANCELLED) {
            throw new InvalidStatusTransitionException("Purchase order is already cancelled");
        }
        po.setStatus(PurchaseOrderStatus.CANCELLED);
        return toResponse(purchaseOrderRepository.save(po), true);
    }

    @Transactional
    public GoodsReceiptResponse receiveGoods(Long id, GoodsReceiptRequest request) {
        if (request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()) {
            String key = request.getIdempotencyKey().trim();
            if (goodsReceiptRepository.existsByIdempotencyKey(key)) {
                throw new DuplicateResourceException("Duplicate goods receipt detected for idempotencyKey: " + key);
            }
        }

        PurchaseOrder po = purchaseOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", "id", id));

        if (po.getStatus() != PurchaseOrderStatus.APPROVED && po.getStatus() != PurchaseOrderStatus.PARTIALLY_RECEIVED) {
            throw new InvalidStatusTransitionException(
                    "Goods can only be received for APPROVED or PARTIALLY_RECEIVED purchase orders. Current status: " + po.getStatus());
        }

        Warehouse warehouse = warehouseService.findActiveEntity(request.getWarehouseId());
        User actor = securityUtils.getCurrentUser();

        Map<Long, PurchaseOrderItem> poItemMap = po.getItems().stream()
                .collect(Collectors.toMap(PurchaseOrderItem::getId, Function.identity()));

        Set<Long> seenItemIds = new HashSet<>();
        GoodsReceipt receipt = GoodsReceipt.builder()
                .receiptNumber(DocumentNumberGenerator.generate("GRN"))
                .idempotencyKey((request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank())
                        ? request.getIdempotencyKey().trim() : null)
                .purchaseOrder(po)
                .warehouse(warehouse)
                .receiptDate(request.getReceiptDate() != null ? request.getReceiptDate() : LocalDate.now())
                .supplierInvoiceRef(request.getSupplierInvoiceRef())
                .status("POSTED")
                .remarks(request.getRemarks())
                .qualityRemarks(request.getQualityRemarks())
                .receivedBy(actor)
                .createdAt(LocalDateTime.now())
                .build();

        boolean anyRejectedOrDamaged = false;
        boolean anyAccepted = false;

        for (GoodsReceiptRequest.ReceiveItemRequest reqItem : request.getItems()) {
            if (!seenItemIds.add(reqItem.getPurchaseOrderItemId())) {
                throw new BadRequestException("Duplicate purchase order item ID in receipt request: " + reqItem.getPurchaseOrderItemId());
            }

            PurchaseOrderItem poItem = poItemMap.get(reqItem.getPurchaseOrderItemId());
            if (poItem == null) {
                throw new BadRequestException("Purchase order item ID " + reqItem.getPurchaseOrderItemId()
                        + " does not belong to purchase order " + po.getPoNumber());
            }

            BigDecimal receiveQty = scale4(reqItem.getReceivedQuantity());
            BigDecimal rejectedQty = scale4OrZero(reqItem.getRejectedQuantity());
            BigDecimal damagedQty = scale4OrZero(reqItem.getDamagedQuantity());
            BigDecimal acceptedQty = reqItem.getAcceptedQuantity() != null
                    ? scale4(reqItem.getAcceptedQuantity())
                    : scale4(receiveQty.subtract(rejectedQty).subtract(damagedQty));

            // Strict GRN Quality Check Rule: Received = Accepted + Rejected + Damaged
            BigDecimal qcSum = scale4(acceptedQty.add(rejectedQty).add(damagedQty));
            if (acceptedQty.compareTo(BigDecimal.ZERO) < 0 || qcSum.compareTo(receiveQty) != 0) {
                throw new BadRequestException(String.format(
                        "Quality inspection mismatch for '%s': Received (%s) must equal Accepted (%s) + Rejected (%s) + Damaged (%s)",
                        poItem.getProduct().getName(), receiveQty, acceptedQty, rejectedQty, damagedQty));
            }

            if (receiveQty.compareTo(poItem.getPendingQuantity()) > 0) {
                throw new BadRequestException(String.format(
                        "Cannot receive %s of '%s': exceeds pending quantity %s",
                        receiveQty, poItem.getProduct().getName(), poItem.getPendingQuantity()));
            }

            if (rejectedQty.compareTo(BigDecimal.ZERO) > 0 || damagedQty.compareTo(BigDecimal.ZERO) > 0) {
                anyRejectedOrDamaged = true;
            }
            if (acceptedQty.compareTo(BigDecimal.ZERO) > 0) {
                anyAccepted = true;
            }

            // Track accepted units against PO pending so rejected/damaged units can still be replaced if needed
            BigDecimal creditedQty = acceptedQty.compareTo(BigDecimal.ZERO) > 0 ? acceptedQty : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
            poItem.setReceivedQuantity(poItem.getReceivedQuantity().add(creditedQty).setScale(4, RoundingMode.HALF_UP));
            poItem.setPendingQuantity(poItem.getOrderedQuantity().subtract(poItem.getReceivedQuantity()).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP));

            GoodsReceiptItem grItem = GoodsReceiptItem.builder()
                    .purchaseOrderItem(poItem)
                    .product(poItem.getProduct())
                    .receivedQuantity(receiveQty)
                    .acceptedQuantity(acceptedQty)
                    .rejectedQuantity(rejectedQty)
                    .damagedQuantity(damagedQty)
                    .batchNumber(reqItem.getBatchNumber())
                    .build();
            receipt.addItem(grItem);
        }

        if (!anyAccepted && anyRejectedOrDamaged) {
            receipt.setStatus("REJECTED");
        } else if (anyRejectedOrDamaged) {
            receipt.setStatus("PARTIALLY_ACCEPTED");
        } else {
            receipt.setStatus("ACCEPTED");
        }

        GoodsReceipt savedReceipt = goodsReceiptRepository.saveAndFlush(receipt);

        // Stage 3 Step 3–4 strict rule: ONLY accepted quantities enter usable raw material inventory!
        for (GoodsReceiptItem grItem : savedReceipt.getItems()) {
            if (grItem.getAcceptedQuantity().compareTo(BigDecimal.ZERO) > 0) {
                inventoryService.addStock(
                        grItem.getProduct(),
                        warehouse,
                        grItem.getAcceptedQuantity(),
                        StockTransactionType.PURCHASE_IN,
                        StockReferenceType.GOODS_RECEIPT,
                        savedReceipt.getId(),
                        String.format("GRN %s accepted against PO %s (Received: %s, Accepted: %s, Rejected: %s, Damaged: %s)",
                                savedReceipt.getReceiptNumber(), po.getPoNumber(),
                                grItem.getReceivedQuantity(), grItem.getAcceptedQuantity(),
                                grItem.getRejectedQuantity(), grItem.getDamagedQuantity()),
                        actor);
            }
        }

        boolean allReceived = po.getItems().stream()
                .allMatch(item -> item.getPendingQuantity().compareTo(BigDecimal.ZERO) == 0);
        po.setStatus(allReceived ? PurchaseOrderStatus.RECEIVED : PurchaseOrderStatus.PARTIALLY_RECEIVED);
        purchaseOrderRepository.save(po);

        auditService.log("WAREHOUSE", "CONFIRM_GRN", "GOODS_RECEIPT", savedReceipt.getId(), savedReceipt.getReceiptNumber(),
                String.format("GRN %s (%s) posted for PO %s in %s%s",
                        savedReceipt.getReceiptNumber(), savedReceipt.getStatus(), po.getPoNumber(),
                        warehouse.getWarehouseCode(),
                        savedReceipt.getSupplierInvoiceRef() != null ? " | Inv/Challan: " + savedReceipt.getSupplierInvoiceRef() : ""),
                actor);

        // Stage 3 Step 5: Notify Manager/Admin, Production & Procurement for material re-verification
        if (anyAccepted) {
            mrpAutomationService.onGoodsReceived(po, warehouse, actor);
        }

        return toReceiptResponse(savedReceipt, po.getStatus());
    }

    @Transactional(readOnly = true)
    public List<GoodsReceiptResponse> getReceiptsByPurchaseOrder(Long poId) {
        PurchaseOrder po = findWithDetails(poId);
        return goodsReceiptRepository.findByPurchaseOrderIdOrderByCreatedAtDesc(poId).stream()
                .map(gr -> toReceiptResponse(gr, po.getStatus()))
                .toList();
    }

    private void validateDates(LocalDate orderDate, LocalDate expectedDeliveryDate) {
        if (expectedDeliveryDate != null && expectedDeliveryDate.isBefore(orderDate)) {
            throw new BadRequestException("Expected delivery date cannot be before order date");
        }
    }

    private void populateItemsAndTotals(PurchaseOrder po, List<PurchaseOrderRequest.PurchaseOrderItemRequest> reqItems) {
        Set<Long> seenProducts = new HashSet<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;

        for (PurchaseOrderRequest.PurchaseOrderItemRequest itemReq : reqItems) {
            if (!seenProducts.add(itemReq.getProductId())) {
                throw new BadRequestException("Duplicate product ID in purchase order items: " + itemReq.getProductId());
            }
            Product product = productService.findEntity(itemReq.getProductId());
            if (!Boolean.TRUE.equals(product.getActive())) {
                throw new BadRequestException("Cannot order inactive product: " + product.getName());
            }

            BigDecimal qty = itemReq.getOrderedQuantity().setScale(4, RoundingMode.HALF_UP);
            BigDecimal unitPrice = itemReq.getUnitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal taxPct = itemReq.getTaxPercentage() != null
                    ? itemReq.getTaxPercentage().setScale(2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            BigDecimal lineBase = qty.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTax = lineBase.multiply(taxPct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = lineBase.add(lineTax).setScale(2, RoundingMode.HALF_UP);

            subtotal = subtotal.add(lineBase);
            totalTax = totalTax.add(lineTax);

            PurchaseOrderItem item = PurchaseOrderItem.builder()
                    .product(product)
                    .orderedQuantity(qty)
                    .receivedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .pendingQuantity(qty)
                    .unitPrice(unitPrice)
                    .taxPercentage(taxPct)
                    .lineTotal(lineTotal)
                    .build();
            po.addItem(item);
        }

        po.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        po.setTaxAmount(totalTax.setScale(2, RoundingMode.HALF_UP));
        po.setGrandTotal(subtotal.add(totalTax).setScale(2, RoundingMode.HALF_UP));
    }

    private PurchaseOrder findWithDetails(Long id) {
        return purchaseOrderRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("PurchaseOrder", "id", id));
    }

    public PurchaseOrderResponse toResponse(PurchaseOrder po, boolean includeItems) {
        List<PurchaseOrderResponse.PurchaseOrderItemResponse> itemResponses = includeItems
                ? po.getItems().stream().map(item -> PurchaseOrderResponse.PurchaseOrderItemResponse.builder()
                        .id(item.getId())
                        .productId(item.getProduct().getId())
                        .productCode(item.getProduct().getProductCode())
                        .productName(item.getProduct().getName())
                        .unitSymbol(item.getProduct().getUnit().getSymbol())
                        .orderedQuantity(item.getOrderedQuantity())
                        .receivedQuantity(item.getReceivedQuantity())
                        .pendingQuantity(item.getPendingQuantity())
                        .unitPrice(item.getUnitPrice())
                        .taxPercentage(item.getTaxPercentage())
                        .lineTotal(item.getLineTotal())
                        .build()).toList()
                : null;

        return PurchaseOrderResponse.builder()
                .id(po.getId())
                .poNumber(po.getPoNumber())
                .supplierId(po.getSupplier().getId())
                .supplierCode(po.getSupplier().getSupplierCode())
                .supplierName(po.getSupplier().getName())
                .productionOrderId(po.getProductionOrder() != null ? po.getProductionOrder().getId() : null)
                .productionOrderNumber(po.getProductionOrder() != null ? po.getProductionOrder().getProductionOrderNumber() : null)
                .purchaseRequisitionId(po.getPurchaseRequisition() != null ? po.getPurchaseRequisition().getId() : null)
                .purchaseRequisitionNumber(po.getPurchaseRequisition() != null ? po.getPurchaseRequisition().getPrNumber() : null)
                .salesOrderId(po.getSalesOrder() != null ? po.getSalesOrder().getId() : null)
                .soNumber(po.getSalesOrder() != null ? po.getSalesOrder().getSoNumber() : null)
                .targetWarehouseId(po.getTargetWarehouse() != null ? po.getTargetWarehouse().getId() : null)
                .targetWarehouseCode(po.getTargetWarehouse() != null ? po.getTargetWarehouse().getWarehouseCode() : null)
                .targetWarehouseName(po.getTargetWarehouse() != null ? po.getTargetWarehouse().getName() : null)
                .orderDate(po.getOrderDate())
                .expectedDeliveryDate(po.getExpectedDeliveryDate())
                .status(po.getStatus())
                .subtotal(po.getSubtotal())
                .taxAmount(po.getTaxAmount())
                .grandTotal(po.getGrandTotal())
                .remarks(po.getRemarks())
                .createdByUsername(po.getCreatedBy().getUsername())
                .approvedByUsername(po.getApprovedBy() != null ? po.getApprovedBy().getUsername() : null)
                .approvedAt(po.getApprovedAt())
                .createdAt(po.getCreatedAt())
                .updatedAt(po.getUpdatedAt())
                .items(itemResponses)
                .build();
    }

    private GoodsReceiptResponse toReceiptResponse(GoodsReceipt gr, PurchaseOrderStatus poStatus) {
        List<GoodsReceiptResponse.GoodsReceiptItemResponse> itemResponses = gr.getItems().stream()
                .map(i -> GoodsReceiptResponse.GoodsReceiptItemResponse.builder()
                        .id(i.getId())
                        .purchaseOrderItemId(i.getPurchaseOrderItem().getId())
                        .productId(i.getProduct().getId())
                        .productCode(i.getProduct().getProductCode())
                        .productName(i.getProduct().getName())
                        .unitSymbol(i.getProduct().getUnit().getSymbol())
                        .receivedQuantity(i.getReceivedQuantity())
                        .acceptedQuantity(i.getAcceptedQuantity())
                        .rejectedQuantity(i.getRejectedQuantity())
                        .damagedQuantity(i.getDamagedQuantity())
                        .batchNumber(i.getBatchNumber())
                        .build())
                .toList();

        return GoodsReceiptResponse.builder()
                .id(gr.getId())
                .receiptNumber(gr.getReceiptNumber())
                .idempotencyKey(gr.getIdempotencyKey())
                .purchaseOrderId(gr.getPurchaseOrder().getId())
                .poNumber(gr.getPurchaseOrder().getPoNumber())
                .purchaseOrderStatus(poStatus)
                .warehouseId(gr.getWarehouse().getId())
                .warehouseCode(gr.getWarehouse().getWarehouseCode())
                .warehouseName(gr.getWarehouse().getName())
                .receiptDate(gr.getReceiptDate())
                .supplierInvoiceRef(gr.getSupplierInvoiceRef())
                .status(gr.getStatus())
                .remarks(gr.getRemarks())
                .qualityRemarks(gr.getQualityRemarks())
                .receivedByUsername(gr.getReceivedBy().getUsername())
                .createdAt(gr.getCreatedAt())
                .items(itemResponses)
                .build();
    }
}
