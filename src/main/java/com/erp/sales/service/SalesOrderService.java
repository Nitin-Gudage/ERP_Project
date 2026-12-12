package com.erp.sales.service;

import com.erp.audit.service.AuditService;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.*;
import com.erp.common.utils.DocumentNumberGenerator;
import com.erp.common.utils.PaginationUtils;
import com.erp.customer.entity.Customer;
import com.erp.customer.service.CustomerService;
import com.erp.exception.BadRequestException;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.InvalidStatusTransitionException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.inventory.entity.Inventory;
import com.erp.inventory.repository.InventoryRepository;
import com.erp.inventory.service.InventoryService;
import com.erp.invoice.entity.Invoice;
import com.erp.invoice.repository.InvoiceRepository;
import com.erp.invoice.service.InvoiceService;
import com.erp.mrp.service.MrpAutomationService;
import com.erp.notification.service.NotificationService;
import com.erp.product.entity.Product;
import com.erp.product.service.ProductService;
import com.erp.production.entity.ProductionOrder;
import com.erp.production.repository.ProductionOrderRepository;
import com.erp.purchase.entity.PurchaseOrder;
import com.erp.purchase.repository.PurchaseOrderRepository;
import com.erp.sales.dto.*;
import com.erp.sales.entity.*;
import com.erp.sales.repository.SalesDeliveryRepository;
import com.erp.sales.repository.SalesOrderRepository;
import com.erp.security.SecurityUtils;
import com.erp.user.entity.User;
import com.erp.warehouse.entity.Warehouse;
import com.erp.warehouse.service.WarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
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
 * Manages the end-to-end Sales Order, Dispatch Authorization, and Invoice lifecycle (Stages 1, 5 & 6).
 *
 * Step-by-step lifecycle of a Sales Order:
 * 1. DRAFT -> Created by Sales Team (prices & GST locked from product master).
 * 2. PENDING_APPROVAL -> Submitted by Sales; Manager/Admin opens Stage 1 Stock Review popup.
 *    - Full stock available  -> Approve for Dispatch (reserves finished goods & authorizes Warehouse).
 *    - Shortage detected     -> Approve for Production (auto-creates linked Production Order for shortage).
 * 3. READY_FOR_DISPATCH_APPROVAL -> After QA-passed production finishes, Manager/Admin reviews & authorizes dispatch.
 * 4. READY_FOR_DISPATCH -> Warehouse packs the authorized dispatch order (READY_TO_DISPATCH) and confirms dispatch.
 * 5. COMPLETED -> Stock deducted, Tax Invoice auto-generated, order locked against edit/delete.
 */
@Service
@RequiredArgsConstructor
public class SalesOrderService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final String NOTIF_REF_SALES_ORDER = "SALES_ORDER";

    private final SalesOrderRepository salesOrderRepository;
    private final SalesDeliveryRepository salesDeliveryRepository;
    private final CustomerService customerService;
    private final WarehouseService warehouseService;
    private final ProductService productService;
    private final InventoryService inventoryService;
    private final InventoryRepository inventoryRepository;
    private final InvoiceService invoiceService;
    private final InvoiceRepository invoiceRepository;
    private final NotificationService notificationService;
    private final MrpAutomationService mrpAutomationService;
    private final ProductionOrderRepository productionOrderRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;
    private final AuditService auditService;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public PageResponse<SalesOrderResponse> getSalesOrders(
            Long customerId, SalesOrderStatus status, LocalDate fromDate, LocalDate toDate,
            String search, int page, int size, String sortBy, String sortDir) {
        Long createdById = securityUtils.isSalesOnly() ? securityUtils.getCurrentUserId() : null;
        return getSalesOrdersByCreator(customerId, createdById, status, fromDate, toDate, search, page, size, sortBy, sortDir);
    }

    @Transactional(readOnly = true)
    public PageResponse<SalesOrderResponse> getSalesOrdersByCreator(
            Long customerId, Long createdById, SalesOrderStatus status, LocalDate fromDate, LocalDate toDate,
            String search, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<SalesOrderResponse> result = salesOrderRepository
                .search(customerId, createdById, status, fromDate, toDate, search, pageable)
                .map(so -> toResponse(so, false));
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public SalesOrderResponse getById(Long id) {
        SalesOrder so = findWithDetails(id);
        enforceSalesOwnerAccess(so);
        return toResponse(so, true);
    }

    @Transactional
    public SalesOrderResponse create(SalesOrderRequest request) {
        Customer customer = customerService.findEntity(request.getCustomerId());
        if (!Boolean.TRUE.equals(customer.getActive())) {
            throw new BadRequestException("Cannot create sales order for inactive customer: " + customer.getName());
        }
        Warehouse warehouse = warehouseService.findActiveEntity(request.getWarehouseId());
        LocalDate today = LocalDate.now();
        validateDatesForCreate(request.getOrderDate(), request.getExpectedDeliveryDate(), today);

        SalesOrder so = SalesOrder.builder()
                .soNumber(DocumentNumberGenerator.generate("SO"))
                .customer(customer)
                .warehouse(warehouse)
                .orderDate(today)
                .expectedDeliveryDate(request.getExpectedDeliveryDate())
                .status(SalesOrderStatus.DRAFT)
                .remarks(request.getRemarks())
                .deleted(false)
                .deleteRequested(false)
                .deleteRequestStatus(DeleteRequestStatus.NONE)
                .createdBy(securityUtils.getCurrentUser())
                .build();

        populateItemsAndTotals(so, request.getItems());
        SalesOrder saved = salesOrderRepository.save(so);
        return toResponse(findWithDetails(saved.getId()), true);
    }

    @Transactional
    public SalesOrderResponse update(Long id, SalesOrderRequest request) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));
        enforceSalesOwnerAccess(so);

        boolean isDraft = so.getStatus() == SalesOrderStatus.DRAFT;
        if (isOrderDispatched(so)) {
            throw new InvalidStatusTransitionException(
                    "Sales order " + so.getSoNumber() + " has already been dispatched (" + so.getStatus() + ") and cannot be edited");
        }
        boolean isEditableAfterApproval =
                so.getEditRequestStatus() == DeleteRequestStatus.APPROVED
                        && !isOrderDispatched(so)
                        && so.getStatus() != SalesOrderStatus.CANCELLED
                        && so.getStatus() != SalesOrderStatus.DELETED;

        if (!isDraft && !isEditableAfterApproval) {
            throw new InvalidStatusTransitionException(
                    "Only DRAFT sales orders can be edited directly. For approved orders (" + so.getStatus()
                            + "), request Manager/Admin edit approval first.");
        }

        Customer customer = customerService.findEntity(request.getCustomerId());
        if (!Boolean.TRUE.equals(customer.getActive())) {
            throw new BadRequestException("Cannot assign an inactive customer: " + customer.getName());
        }
        Warehouse warehouse = warehouseService.findActiveEntity(request.getWarehouseId());
        validateDatesForUpdate(so.getOrderDate(), request.getExpectedDeliveryDate());

        boolean wasAlreadyApproved =
                so.getStatus() == SalesOrderStatus.READY_FOR_DISPATCH
                        || so.getStatus() == SalesOrderStatus.IN_PRODUCTION
                        || so.getStatus() == SalesOrderStatus.CONFIRMED;

        if (wasAlreadyApproved) {
            releaseOrderReservations(so);
        }

        so.setCustomer(customer);
        so.setWarehouse(warehouse);
        // Preserve original order date (immutable after creation)
        so.setExpectedDeliveryDate(request.getExpectedDeliveryDate());
        so.setRemarks(request.getRemarks());

        so.clearItems();
        salesOrderRepository.flush();
        populateItemsAndTotals(so, request.getItems());

        if (!isDraft) {
            // Consume one-time edit approval cleanly
            so.setEditRequested(false);
            so.setEditRequestStatus(DeleteRequestStatus.NONE);
        }

        salesOrderRepository.saveAndFlush(so);

        if (wasAlreadyApproved) {
            User actor = securityUtils.getCurrentUser();
            List<SalesOrderItem> sortedItems = so.getItems().stream()
                    .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                    .toList();
            for (SalesOrderItem item : sortedItems) {
                BigDecimal reserved = inventoryService.reserveAvailableUpTo(
                        item.getProduct(), so.getWarehouse(), item.getOrderedQuantity());
                item.setReservedQuantity(reserved);
            }
            salesOrderRepository.saveAndFlush(so);
            mrpAutomationService.onSalesOrderApproved(so, actor);
        }

        return toResponse(findWithDetails(so.getId()), true);
    }

    @Transactional
    public SalesOrderResponse requestEdit(Long id, EditSalesOrderRequest request) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));
        enforceSalesOwnerAccess(so);

        if (so.getStatus() == SalesOrderStatus.DRAFT) {
            throw new BadRequestException("DRAFT orders can be edited directly without approval");
        }
        if (isOrderDispatched(so)
                || so.getStatus() == SalesOrderStatus.CANCELLED
                || so.getStatus() == SalesOrderStatus.DELETED) {
            throw new InvalidStatusTransitionException(
                    "Cannot request edit approval for an order that is dispatched or closed (Status: " + so.getStatus() + ")");
        }
        if (so.getEditRequestStatus() == DeleteRequestStatus.PENDING) {
            throw new BadRequestException("An edit approval request is already pending for order " + so.getSoNumber());
        }
        if (so.getEditRequestStatus() == DeleteRequestStatus.APPROVED) {
            throw new BadRequestException("Edit access is already approved for order " + so.getSoNumber());
        }

        User actor = securityUtils.getCurrentUser();
        so.setEditRequested(true);
        so.setEditRequestStatus(DeleteRequestStatus.PENDING);
        so.setEditReason(request.getReason().trim());
        so.setEditRequestedBy(actor);
        so.setEditRequestedAt(LocalDateTime.now());
        so.setEditReviewedBy(null);
        so.setEditReviewedAt(null);
        salesOrderRepository.save(so);

        notificationService.notifyRoles(
                List.of(RoleName.ADMIN, RoleName.MANAGER),
                "Sales Order Edit Approval Required",
                String.format("%s requested permission to edit %s (%s, Status: %s). Reason: %s",
                        actor.getUsername(), so.getSoNumber(), so.getCustomer().getName(), so.getStatus(), request.getReason().trim()),
                "SALES_EDIT_REQUEST",
                NOTIF_REF_SALES_ORDER,
                so.getId(),
                "PENDING",
                actor
        );

        return toResponse(findWithDetails(so.getId()), true);
    }

    @Transactional
    public SalesOrderResponse approveEdit(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getStatus() == SalesOrderStatus.DRAFT) {
            throw new BadRequestException("DRAFT orders can already be edited directly");
        }
        if (isOrderDispatched(so)
                || so.getStatus() == SalesOrderStatus.CANCELLED
                || so.getStatus() == SalesOrderStatus.DELETED) {
            throw new InvalidStatusTransitionException(
                    "Cannot enable editing for an order that is dispatched or closed (Status: " + so.getStatus() + ")");
        }

        User reviewer = securityUtils.getCurrentUser();
        User requester = so.getEditRequestedBy() != null ? so.getEditRequestedBy() : so.getCreatedBy();

        so.setEditRequested(false);
        so.setEditRequestStatus(DeleteRequestStatus.APPROVED);
        so.setEditReviewedBy(reviewer);
        so.setEditReviewedAt(LocalDateTime.now());
        salesOrderRepository.save(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "APPROVED");
        if (requester != null && !requester.getId().equals(reviewer.getId())) {
            notificationService.notifyUser(
                    requester,
                    "Sales Order Edit Approved",
                    String.format("%s approved editing for %s. You can now edit and save the updated order.",
                            reviewer.getUsername(), so.getSoNumber()),
                    "SALES_EDIT_APPROVED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "APPROVED",
                    reviewer
            );
        }

        return toResponse(findWithDetails(so.getId()), true);
    }

    @Transactional
    public SalesOrderResponse rejectEdit(Long id, String remarks) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getEditRequestStatus() != DeleteRequestStatus.PENDING) {
            throw new BadRequestException("No pending edit request found for order " + so.getSoNumber());
        }

        User reviewer = securityUtils.getCurrentUser();
        User requester = so.getEditRequestedBy();

        so.setEditRequested(false);
        so.setEditRequestStatus(DeleteRequestStatus.REJECTED);
        so.setEditReviewedBy(reviewer);
        so.setEditReviewedAt(LocalDateTime.now());
        salesOrderRepository.save(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "REJECTED");
        if (requester != null && !requester.getId().equals(reviewer.getId())) {
            String note = (remarks != null && !remarks.isBlank()) ? " Remarks: " + remarks.trim() : "";
            notificationService.notifyUser(
                    requester,
                    "Sales Order Edit Rejected",
                    String.format("%s rejected your edit request for %s.%s",
                            reviewer.getUsername(), so.getSoNumber(), note),
                    "SALES_EDIT_REJECTED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "REJECTED",
                    reviewer
            );
        }

        return toResponse(findWithDetails(so.getId()), true);
    }

    /**
     * Sales submits/confirms a received order -> moves to PENDING_APPROVAL and notifies Manager/Admin to approve or reject.
     */
    @Transactional
    public SalesOrderResponse confirm(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));
        enforceSalesOwnerAccess(so);

        if (so.getStatus() != SalesOrderStatus.DRAFT) {
            throw new InvalidStatusTransitionException(
                    "Only DRAFT sales orders can be submitted for approval. Current status: " + so.getStatus());
        }

        User actor = securityUtils.getCurrentUser();
        so.setStatus(SalesOrderStatus.PENDING_APPROVAL);
        so.setConfirmedBy(actor);
        so.setConfirmedAt(LocalDateTime.now());
        so.setDispatchApproved(false);
        salesOrderRepository.saveAndFlush(so);

        notificationService.notifyRoles(
                List.of(RoleName.ADMIN, RoleName.MANAGER),
                "Sales Order Approval Required",
                String.format("%s submitted %s (%s, Total: %s) for approval. Approve to check stock & route to Dispatch or Production, or Reject with reason.",
                        actor.getUsername(), so.getSoNumber(), so.getCustomer().getName(), so.getGrandTotal()),
                "SALES_ORDER_APPROVAL_REQUIRED",
                NOTIF_REF_SALES_ORDER,
                so.getId(),
                "PENDING",
                actor
        );

        return toResponse(findWithDetails(so.getId()), true);
    }

    /**
     * Manager/Admin approves a received Sales Order:
     * - Reserves available finished goods stock.
     * - If 100% available -> READY_FOR_DISPATCH (directly approved for Warehouse dispatch).
     * - Otherwise -> IN_PRODUCTION (auto-creates linked Production Orders & Draft RM Purchase Orders if needed).
     */
    @Transactional
    public SalesOrderResponse approve(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getStatus() != SalesOrderStatus.PENDING_APPROVAL && so.getStatus() != SalesOrderStatus.DRAFT) {
            throw new InvalidStatusTransitionException(
                    "Only PENDING_APPROVAL or DRAFT sales orders can be approved. Current status: " + so.getStatus());
        }

        User approver = securityUtils.getCurrentUser();
        if (so.getConfirmedBy() == null) {
            so.setConfirmedBy(approver);
            so.setConfirmedAt(LocalDateTime.now());
        }

        List<SalesOrderItem> sortedItems = so.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .toList();

        for (SalesOrderItem item : sortedItems) {
            BigDecimal reserved = inventoryService.reserveAvailableUpTo(
                    item.getProduct(), so.getWarehouse(), item.getOrderedQuantity());
            item.setReservedQuantity(reserved);
        }

        so.setApprovedBy(approver);
        so.setApprovedAt(LocalDateTime.now());
        so.setRejectionReason(null);
        so.setRejectedBy(null);
        so.setRejectedAt(null);
        salesOrderRepository.saveAndFlush(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "APPROVED");
        mrpAutomationService.onSalesOrderApproved(so, approver);

        return toResponse(findWithDetails(so.getId()), true);
    }

    /**
     * Manager/Admin rejects a received Sales Order with a mandatory message and notifies the Sales user.
     */
    @Transactional
    public SalesOrderResponse reject(Long id, RejectSalesOrderRequest request) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getStatus() != SalesOrderStatus.PENDING_APPROVAL && so.getStatus() != SalesOrderStatus.DRAFT) {
            throw new InvalidStatusTransitionException(
                    "Only PENDING_APPROVAL or DRAFT sales orders can be rejected. Current status: " + so.getStatus());
        }

        User reviewer = securityUtils.getCurrentUser();
        String reason = request.getReason().trim();
        releaseOrderReservations(so);
        so.setStatus(SalesOrderStatus.REJECTED);
        so.setDispatchApproved(false);
        so.setRejectionReason(reason);
        so.setRejectedBy(reviewer);
        so.setRejectedAt(LocalDateTime.now());
        salesOrderRepository.save(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "REJECTED");
        if (so.getCreatedBy() != null && !so.getCreatedBy().getId().equals(reviewer.getId())) {
            notificationService.notifyUser(
                    so.getCreatedBy(),
                    "Sales Order Rejected",
                    String.format("%s rejected %s (%s). Message: %s",
                            reviewer.getUsername(), so.getSoNumber(), so.getCustomer().getName(), reason),
                    "SALES_ORDER_REJECTED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "REJECTED",
                    reviewer
            );
        }

        return toResponse(findWithDetails(so.getId()), true);
    }

    /**
     * Stage 1 Step 2: Manager/Admin Stock Review Popup Payload.
     */
    @Transactional(readOnly = true)
    public SalesOrderReviewResponse getReviewDetails(Long id) {
        SalesOrder so = findWithDetails(id);
        BigDecimal totalOrdered = BigDecimal.ZERO;
        BigDecimal totalAvail = BigDecimal.ZERO;
        BigDecimal totalProdReq = BigDecimal.ZERO;
        List<SalesOrderReviewResponse.ItemReview> itemReviews = new ArrayList<>();

        for (SalesOrderItem item : so.getItems()) {
            Optional<Inventory> invOpt = inventoryRepository.findByProductIdAndWarehouseId(
                    item.getProduct().getId(), so.getWarehouse().getId());
            BigDecimal physical = invOpt.map(Inventory::getQuantityOnHand).orElse(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            BigDecimal reserved = invOpt.map(Inventory::getReservedQuantity).orElse(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            BigDecimal available = invOpt.map(Inventory::getAvailableQuantity).orElse(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            // Include any stock already reserved specifically for this order if re-reviewing
            BigDecimal effectiveAvail = available.add(item.getReservedQuantity()).setScale(4, RoundingMode.HALF_UP);
            BigDecimal prodReq = item.getOrderedQuantity().subtract(effectiveAvail).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);

            totalOrdered = totalOrdered.add(item.getOrderedQuantity());
            totalAvail = totalAvail.add(effectiveAvail.min(item.getOrderedQuantity()));
            totalProdReq = totalProdReq.add(prodReq);

            itemReviews.add(SalesOrderReviewResponse.ItemReview.builder()
                    .salesOrderItemId(item.getId())
                    .productId(item.getProduct().getId())
                    .productCode(item.getProduct().getProductCode())
                    .productName(item.getProduct().getName())
                    .unitSymbol(item.getProduct().getUnit().getSymbol())
                    .orderedQuantity(item.getOrderedQuantity())
                    .physicalStock(physical)
                    .reservedStock(reserved)
                    .availableStock(available)
                    .productionRequired(prodReq)
                    .unitPrice(item.getUnitPrice())
                    .lineTotal(item.getLineTotal())
                    .build());
        }

        String condition;
        if (totalProdReq.compareTo(BigDecimal.ZERO) == 0) {
            condition = "ALL_STOCK_AVAILABLE";
        } else if (totalAvail.compareTo(BigDecimal.ZERO) > 0) {
            condition = "PARTIAL_STOCK_AVAILABLE";
        } else {
            condition = "ZERO_STOCK_AVAILABLE";
        }

        return SalesOrderReviewResponse.builder()
                .salesOrderId(so.getId())
                .soNumber(so.getSoNumber())
                .status(so.getStatus())
                .customerCode(so.getCustomer().getCustomerCode())
                .customerName(so.getCustomer().getName())
                .customerPhone(so.getCustomer().getPhone())
                .salespersonUsername(so.getCreatedBy().getUsername())
                .orderDate(so.getOrderDate())
                .expectedDeliveryDate(so.getExpectedDeliveryDate())
                .warehouseId(so.getWarehouse().getId())
                .warehouseCode(so.getWarehouse().getWarehouseCode())
                .warehouseName(so.getWarehouse().getName())
                .subtotal(so.getSubtotal())
                .taxAmount(so.getTaxAmount())
                .grandTotal(so.getGrandTotal())
                .remarks(so.getRemarks())
                .stockCondition(condition)
                .canApproveDispatch(totalProdReq.compareTo(BigDecimal.ZERO) == 0)
                .requiresProduction(totalProdReq.compareTo(BigDecimal.ZERO) > 0)
                .totalOrderedQuantity(totalOrdered)
                .totalAvailableQuantity(totalAvail)
                .totalProductionRequired(totalProdReq)
                .items(itemReviews)
                .build();
    }

    /**
     * Stage 1 Action: Approve directly for Dispatch (STRICT: only permitted when 100% stock is available).
     * Reserves all required finished goods and creates an AUTHORIZED Warehouse Dispatch Order.
     */
    @Transactional
    public SalesOrderResponse approveForDispatch(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getStatus() != SalesOrderStatus.PENDING_APPROVAL
                && so.getStatus() != SalesOrderStatus.PENDING_REVIEW
                && so.getStatus() != SalesOrderStatus.DRAFT) {
            throw new InvalidStatusTransitionException(
                    "Only pending or draft sales orders can be approved for dispatch. Current status: " + so.getStatus());
        }

        if (salesDeliveryRepository.existsBySalesOrderIdAndStatusIn(
                so.getId(), List.of(DispatchStatus.AUTHORIZED, DispatchStatus.PICKING, DispatchStatus.PACKING, DispatchStatus.READY_TO_DISPATCH, DispatchStatus.DISPATCHED))) {
            throw new BadRequestException("A warehouse dispatch order already exists for " + so.getSoNumber());
        }

        // Verify 100% stock availability BEFORE reserving
        for (SalesOrderItem item : so.getItems()) {
            BigDecimal avail = inventoryService.getAvailableQuantity(item.getProduct().getId(), so.getWarehouse().getId());
            if (avail.compareTo(item.getOrderedQuantity()) < 0) {
                throw new BadRequestException(String.format(
                        "Cannot approve %s directly for dispatch: '%s' requires %s, only %s available. Use 'Approve for Production' instead.",
                        so.getSoNumber(), item.getProduct().getName(), item.getOrderedQuantity(), avail));
            }
        }

        User approver = securityUtils.getCurrentUser();
        SalesOrderStatus prev = so.getStatus();
        if (so.getConfirmedBy() == null) {
            so.setConfirmedBy(approver);
            so.setConfirmedAt(LocalDateTime.now());
        }

        List<SalesOrderItem> sortedItems = so.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .toList();
        for (SalesOrderItem item : sortedItems) {
            BigDecimal reserved = inventoryService.reserveAvailableUpTo(item.getProduct(), so.getWarehouse(), item.getOrderedQuantity());
            item.setReservedQuantity(reserved);
        }

        so.setApprovedBy(approver);
        so.setApprovedAt(LocalDateTime.now());
        so.setStatus(SalesOrderStatus.DISPATCH_APPROVED);
        so.setDispatchApproved(true);
        so.setDispatchApprovedBy(approver);
        so.setDispatchApprovedAt(LocalDateTime.now());
        salesOrderRepository.saveAndFlush(so);

        SalesDelivery dispatchOrder = createAuthorizedDispatchOrder(so, approver);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "APPROVED");
        auditService.recordApproval(NOTIF_REF_SALES_ORDER, so.getId(), so.getSoNumber(),
                "APPROVE_FOR_DISPATCH", prev.name(), SalesOrderStatus.DISPATCH_APPROVED.name(),
                "100% stock reserved; Dispatch Order " + dispatchOrder.getDeliveryNumber() + " authorized", approver);

        notificationService.notifyRoles(
                List.of(RoleName.WAREHOUSE),
                "Authorized Dispatch Order Ready",
                String.format("Dispatch %s authorized for %s (%s). All items reserved in %s — ready for picking & packing.",
                        dispatchOrder.getDeliveryNumber(), so.getSoNumber(), so.getCustomer().getName(), so.getWarehouse().getName()),
                "DISPATCH_AUTHORIZED",
                NOTIF_REF_SALES_ORDER,
                so.getId(),
                "INFO",
                approver
        );
        if (so.getCreatedBy() != null && !so.getCreatedBy().getId().equals(approver.getId())) {
            notificationService.notifyUser(
                    so.getCreatedBy(),
                    "Sales Order Approved for Dispatch",
                    String.format("%s approved %s for dispatch (%s).", approver.getUsername(), so.getSoNumber(), dispatchOrder.getDeliveryNumber()),
                    "SALES_ORDER_APPROVED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "APPROVED",
                    approver
            );
        }

        return toResponse(findWithDetails(so.getId()), true);
    }

    /**
     * Stage 1 Action: Approve for Production (reserves available stock and creates production orders strictly for shortage quantities).
     */
    @Transactional
    public SalesOrderResponse approveForProduction(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getStatus() != SalesOrderStatus.PENDING_APPROVAL
                && so.getStatus() != SalesOrderStatus.PENDING_REVIEW
                && so.getStatus() != SalesOrderStatus.WAITING_PRODUCTION_APPROVAL
                && so.getStatus() != SalesOrderStatus.DRAFT) {
            throw new InvalidStatusTransitionException(
                    "Only pending or draft sales orders can be approved for production. Current status: " + so.getStatus());
        }

        User approver = securityUtils.getCurrentUser();
        SalesOrderStatus prev = so.getStatus();
        if (so.getConfirmedBy() == null) {
            so.setConfirmedBy(approver);
            so.setConfirmedAt(LocalDateTime.now());
        }

        List<SalesOrderItem> sortedItems = so.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .toList();
        for (SalesOrderItem item : sortedItems) {
            BigDecimal reserved = inventoryService.reserveAvailableUpTo(item.getProduct(), so.getWarehouse(), item.getOrderedQuantity());
            item.setReservedQuantity(reserved);
        }

        so.setApprovedBy(approver);
        so.setApprovedAt(LocalDateTime.now());
        salesOrderRepository.saveAndFlush(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "APPROVED");
        mrpAutomationService.onSalesOrderApproved(so, approver);
        auditService.recordApproval(NOTIF_REF_SALES_ORDER, so.getId(), so.getSoNumber(),
                "APPROVE_FOR_PRODUCTION", prev.name(), so.getStatus().name(),
                "Approved for production on shortage quantities", approver);

        return toResponse(findWithDetails(so.getId()), true);
    }

    /**
     * Stage 1 Action: Manager/Admin requests Sales Order modification (returns to DRAFT & unlocks edit).
     */
    @Transactional
    public SalesOrderResponse requestModification(Long id, String remarks) {
        if (remarks == null || remarks.isBlank()) {
            throw new BadRequestException("Modification remarks are required");
        }
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getStatus() != SalesOrderStatus.PENDING_APPROVAL
                && so.getStatus() != SalesOrderStatus.PENDING_REVIEW) {
            throw new InvalidStatusTransitionException(
                    "Only pending sales orders can be returned for modification. Current status: " + so.getStatus());
        }

        User reviewer = securityUtils.getCurrentUser();
        SalesOrderStatus prev = so.getStatus();
        so.setStatus(SalesOrderStatus.DRAFT);
        so.setEditRequestStatus(DeleteRequestStatus.NONE);
        so.setRejectionReason("Modification requested: " + remarks.trim());
        salesOrderRepository.save(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "INFO");
        auditService.recordApproval(NOTIF_REF_SALES_ORDER, so.getId(), so.getSoNumber(),
                "REQUEST_MODIFICATION", prev.name(), SalesOrderStatus.DRAFT.name(), remarks.trim(), reviewer);

        if (so.getCreatedBy() != null) {
            notificationService.notifyUser(
                    so.getCreatedBy(),
                    "Sales Order Modification Requested",
                    String.format("%s returned %s to DRAFT for modification: %s",
                            reviewer.getUsername(), so.getSoNumber(), remarks.trim()),
                    "SALES_ORDER_MODIFICATION_REQUESTED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "INFO",
                    reviewer
            );
        }

        return toResponse(findWithDetails(so.getId()), true);
    }

    /**
     * Stage 5 Step 1: Manager/Admin Dispatch Approval Popup Payload with strict lifecycle, production, and stock checks.
     */
    @Transactional(readOnly = true)
    public DispatchReviewResponse getDispatchReview(Long id) {
        SalesOrder so = findWithDetails(id);
        List<ProductionOrder> linkedProds = productionOrderRepository.findBySalesOrderIdOrderByIdDesc(so.getId());
        List<String> blockingReasons = new ArrayList<>();

        // 1. Validate Sales Order is at a meaningful pre-dispatch stage
        if (so.getStatus() == SalesOrderStatus.DELIVERED
                || so.getStatus() == SalesOrderStatus.COMPLETED
                || so.getStatus() == SalesOrderStatus.CANCELLED
                || so.getStatus() == SalesOrderStatus.DELETED
                || so.getStatus() == SalesOrderStatus.REJECTED) {
            blockingReasons.add("Sales order is already " + so.getStatus() + " and cannot be authorized for dispatch");
        } else if (so.getStatus() == SalesOrderStatus.DRAFT
                || so.getStatus() == SalesOrderStatus.PENDING_REVIEW
                || so.getStatus() == SalesOrderStatus.PENDING_APPROVAL) {
            blockingReasons.add("Sales order must first complete Stage 1 Manager Stock Review (Current status: " + so.getStatus() + ")");
        } else if (so.getStatus() == SalesOrderStatus.IN_PRODUCTION
                || so.getStatus() == SalesOrderStatus.WAITING_PRODUCTION_APPROVAL) {
            blockingReasons.add("Production is not yet completed and approved into Finished Goods inventory (Current status: " + so.getStatus() + ")");
        } else if (Boolean.TRUE.equals(so.getDispatchApproved())
                || so.getStatus() == SalesOrderStatus.DISPATCH_APPROVED
                || so.getStatus() == SalesOrderStatus.DISPATCH_IN_PROGRESS) {
            blockingReasons.add("Warehouse dispatch has already been authorized for " + so.getSoNumber());
        }

        // 2. Validate ALL linked production orders are COMPLETED with full accepted quantity
        for (ProductionOrder p : linkedProds) {
            if (p.getStatus() == ProductionOrderStatus.PENDING_APPROVAL
                    || p.getStatus() == ProductionOrderStatus.COMPLETION_SUBMITTED
                    || p.getStatus() == ProductionOrderStatus.QUALITY_INSPECTION) {
                blockingReasons.add("Production completion / quality approval is still pending for " + p.getProductionOrderNumber());
            } else if (p.getStatus() != ProductionOrderStatus.COMPLETED
                    && p.getStatus() != ProductionOrderStatus.CANCELLED
                    && p.getStatus() != ProductionOrderStatus.REJECTED) {
                blockingReasons.add("Production order " + p.getProductionOrderNumber() + " is not yet COMPLETED (Status: " + p.getStatus() + ")");
            } else if (p.getStatus() == ProductionOrderStatus.COMPLETED) {
                BigDecimal accepted = p.getProducedQuantity();
                if (accepted != null && accepted.compareTo(p.getPlannedQuantity()) < 0) {
                    blockingReasons.add(String.format("Production order %s accepted qty (%s) is below planned qty (%s)",
                            p.getProductionOrderNumber(), accepted.stripTrailingZeros().toPlainString(),
                            p.getPlannedQuantity().stripTrailingZeros().toPlainString()));
                }
            }
        }

        // 3. Validate no duplicate active or completed dispatch order exists
        boolean activeDispatchExists = salesDeliveryRepository.existsBySalesOrderIdAndStatusIn(
                so.getId(), List.of(DispatchStatus.AUTHORIZED, DispatchStatus.PICKING, DispatchStatus.PACKING, DispatchStatus.READY_TO_DISPATCH, DispatchStatus.DISPATCHED));
        if (activeDispatchExists) {
            blockingReasons.add("A warehouse dispatch order already exists for " + so.getSoNumber());
        }

        // 4. Validate 100% required Finished Goods physical & usable stock in warehouse
        List<DispatchReviewResponse.ItemDispatchReadiness> readiness = new ArrayList<>();
        boolean anyPendingItem = false;
        for (SalesOrderItem item : so.getItems()) {
            if (item.getPendingQuantity().compareTo(BigDecimal.ZERO) > 0) {
                anyPendingItem = true;
            }
            Optional<Inventory> invOpt = inventoryRepository.findByProductIdAndWarehouseId(
                    item.getProduct().getId(), so.getWarehouse().getId());
            BigDecimal physical = invOpt.map(Inventory::getQuantityOnHand).orElse(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            BigDecimal avail = invOpt.map(Inventory::getAvailableQuantity).orElse(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
            BigDecimal totalUsable = item.getReservedQuantity().add(avail);
            boolean itemReady = item.getPendingQuantity().compareTo(BigDecimal.ZERO) > 0
                    && totalUsable.compareTo(item.getPendingQuantity()) >= 0
                    && physical.compareTo(item.getPendingQuantity()) >= 0;
            if (item.getPendingQuantity().compareTo(BigDecimal.ZERO) > 0 && !itemReady) {
                blockingReasons.add(String.format("Product '%s' requires %s in %s, only %s reserved + %s available (Physical: %s)",
                        item.getProduct().getName(), item.getPendingQuantity().stripTrailingZeros().toPlainString(),
                        so.getWarehouse().getWarehouseCode(),
                        item.getReservedQuantity().stripTrailingZeros().toPlainString(),
                        avail.stripTrailingZeros().toPlainString(),
                        physical.stripTrailingZeros().toPlainString()));
            }
            readiness.add(DispatchReviewResponse.ItemDispatchReadiness.builder()
                    .salesOrderItemId(item.getId())
                    .productId(item.getProduct().getId())
                    .productCode(item.getProduct().getProductCode())
                    .productName(item.getProduct().getName())
                    .unitSymbol(item.getProduct().getUnit().getSymbol())
                    .orderedQuantity(item.getOrderedQuantity())
                    .reservedQuantity(item.getReservedQuantity())
                    .availableStock(avail)
                    .physicalStock(physical)
                    .ready(itemReady)
                    .build());
        }
        if (!anyPendingItem) {
            blockingReasons.add("All items on " + so.getSoNumber() + " have already been delivered");
        }

        List<DispatchReviewResponse.LinkedProductionStatus> prodStatuses = linkedProds.stream()
                .map(p -> DispatchReviewResponse.LinkedProductionStatus.builder()
                        .id(p.getId())
                        .productionOrderNumber(p.getProductionOrderNumber())
                        .productName(p.getFinishedProduct().getName())
                        .status(p.getStatus().name())
                        .plannedQuantity(p.getPlannedQuantity())
                        .acceptedQuantity(p.getProducedQuantity())
                        .rejectedQuantity(p.getRejectedQuantity())
                        .build())
                .toList();

        return DispatchReviewResponse.builder()
                .salesOrderId(so.getId())
                .soNumber(so.getSoNumber())
                .status(so.getStatus())
                .customerCode(so.getCustomer().getCustomerCode())
                .customerName(so.getCustomer().getName())
                .warehouseCode(so.getWarehouse().getWarehouseCode())
                .warehouseName(so.getWarehouse().getName())
                .orderDate(so.getOrderDate())
                .expectedDeliveryDate(so.getExpectedDeliveryDate())
                .grandTotal(so.getGrandTotal())
                .eligibleForDispatch(blockingReasons.isEmpty())
                .blockingReasons(blockingReasons)
                .linkedProductions(prodStatuses)
                .items(readiness)
                .build();
    }

    /**
     * Stage 5 Step 2: Manager/Admin approves Dispatch — enforces strict sequence (production complete + 100% FG stock),
     * reserves complete quantities, creates an AUTHORIZED Warehouse Dispatch Order (DEL-0001), and notifies Warehouse.
     */
    @Transactional
    public SalesOrderResponse approveDispatch(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (Boolean.TRUE.equals(so.getDispatchApproved())) {
            throw new BadRequestException("Warehouse dispatch has already been approved for " + so.getSoNumber());
        }

        if (so.getStatus() != SalesOrderStatus.READY_FOR_DISPATCH_APPROVAL
                && so.getStatus() != SalesOrderStatus.PRODUCTION_COMPLETED
                && so.getStatus() != SalesOrderStatus.CONFIRMED
                && so.getStatus() != SalesOrderStatus.READY_FOR_DISPATCH) {
            throw new InvalidStatusTransitionException(
                    "Warehouse dispatch can only be approved once required stock is ready and all production is completed. Current status: " + so.getStatus());
        }

        if (salesDeliveryRepository.existsBySalesOrderIdAndStatusIn(
                so.getId(), List.of(DispatchStatus.AUTHORIZED, DispatchStatus.PICKING, DispatchStatus.PACKING, DispatchStatus.READY_TO_DISPATCH, DispatchStatus.DISPATCHED))) {
            throw new BadRequestException("A warehouse dispatch order already exists for " + so.getSoNumber());
        }

        // Validate ALL linked production orders are COMPLETED with full accepted quantity
        List<ProductionOrder> linkedProds = productionOrderRepository.findBySalesOrderIdOrderByIdDesc(so.getId());
        for (ProductionOrder p : linkedProds) {
            if (p.getStatus() != ProductionOrderStatus.COMPLETED
                    && p.getStatus() != ProductionOrderStatus.CANCELLED
                    && p.getStatus() != ProductionOrderStatus.REJECTED) {
                throw new BadRequestException("Cannot approve dispatch while production order "
                        + p.getProductionOrderNumber() + " is not COMPLETED (Status: " + p.getStatus() + ")");
            }
            if (p.getStatus() == ProductionOrderStatus.COMPLETED) {
                BigDecimal accepted = p.getProducedQuantity();
                if (accepted != null && accepted.compareTo(p.getPlannedQuantity()) < 0) {
                    throw new BadRequestException(String.format(
                            "Cannot approve dispatch: production order %s accepted qty (%s) is below planned qty (%s)",
                            p.getProductionOrderNumber(), accepted, p.getPlannedQuantity()));
                }
            }
        }

        User approver = securityUtils.getCurrentUser();
        SalesOrderStatus prev = so.getStatus();

        // Reserve any remaining unreserved quantities & verify 100% physical + reserved coverage
        List<SalesOrderItem> sortedItems = so.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .toList();
        for (SalesOrderItem item : sortedItems) {
            if (item.getPendingQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BadRequestException("Order " + so.getSoNumber() + " has no pending quantity left to dispatch");
            }
            BigDecimal unreservedNeed = item.getPendingQuantity()
                    .subtract(item.getReservedQuantity())
                    .max(BigDecimal.ZERO)
                    .setScale(4, RoundingMode.HALF_UP);
            if (unreservedNeed.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal reservedNow = inventoryService.reserveAvailableUpTo(item.getProduct(), so.getWarehouse(), unreservedNeed);
                if (reservedNow.compareTo(BigDecimal.ZERO) > 0) {
                    item.setReservedQuantity(item.getReservedQuantity().add(reservedNow).setScale(4, RoundingMode.HALF_UP));
                }
            }
            Optional<Inventory> invOpt = inventoryRepository.findByProductIdAndWarehouseId(
                    item.getProduct().getId(), so.getWarehouse().getId());
            BigDecimal physical = invOpt.map(Inventory::getQuantityOnHand).orElse(BigDecimal.ZERO);
            if (item.getReservedQuantity().compareTo(item.getPendingQuantity()) < 0
                    || physical.compareTo(item.getPendingQuantity()) < 0) {
                throw new BadRequestException(String.format(
                        "Cannot approve dispatch: '%s' requires %s in warehouse stock (Reserved: %s, Physical: %s).",
                        item.getProduct().getName(), item.getPendingQuantity(), item.getReservedQuantity(), physical));
            }
        }

        so.setStatus(SalesOrderStatus.DISPATCH_APPROVED);
        so.setDispatchApproved(true);
        so.setDispatchApprovedBy(approver);
        so.setDispatchApprovedAt(LocalDateTime.now());
        salesOrderRepository.saveAndFlush(so);

        SalesDelivery dispatchOrder = createAuthorizedDispatchOrder(so, approver);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "APPROVED");
        auditService.recordApproval(NOTIF_REF_SALES_ORDER, so.getId(), so.getSoNumber(),
                "APPROVE_DISPATCH", prev.name(), SalesOrderStatus.DISPATCH_APPROVED.name(),
                "Authorized Warehouse Dispatch Order " + dispatchOrder.getDeliveryNumber(), approver);

        notificationService.notifyRoles(
                List.of(RoleName.WAREHOUSE),
                "Dispatch Order Authorized — Prepare Picking & Packing",
                String.format("Dispatch %s authorized by %s for %s (%s) in %s. Pick, pack, and confirm complete dispatch.",
                        dispatchOrder.getDeliveryNumber(), approver.getUsername(), so.getSoNumber(),
                        so.getCustomer().getName(), so.getWarehouse().getName()),
                "WAREHOUSE_DISPATCH_READY",
                NOTIF_REF_SALES_ORDER,
                so.getId(),
                "INFO",
                approver
        );

        return toResponse(findWithDetails(so.getId()), true);
    }

    @Transactional
    public SalesOrderResponse rejectDispatch(Long id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("A reason is required to reject dispatch");
        }
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));
        User reviewer = securityUtils.getCurrentUser();
        SalesOrderStatus prev = so.getStatus();
        so.setDispatchApproved(false);
        so.setRejectionReason("Dispatch rejected: " + reason.trim());
        salesOrderRepository.save(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "REJECTED");
        auditService.recordApproval(NOTIF_REF_SALES_ORDER, so.getId(), so.getSoNumber(),
                "REJECT_DISPATCH", prev.name(), so.getStatus().name(), reason.trim(), reviewer);

        if (so.getCreatedBy() != null) {
            notificationService.notifyUser(
                    so.getCreatedBy(),
                    "Dispatch Approval Rejected",
                    String.format("%s rejected dispatch approval for %s. Reason: %s",
                            reviewer.getUsername(), so.getSoNumber(), reason.trim()),
                    "DISPATCH_REJECTED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "REJECTED",
                    reviewer
            );
        }

        return toResponse(findWithDetails(so.getId()), true);
    }

    private SalesDelivery createAuthorizedDispatchOrder(SalesOrder so, User approver) {
        SalesDelivery dispatch = SalesDelivery.builder()
                .deliveryNumber(DocumentNumberGenerator.generate("DEL"))
                .salesOrder(so)
                .warehouse(so.getWarehouse())
                .deliveryDate(so.getExpectedDeliveryDate() != null ? so.getExpectedDeliveryDate() : LocalDate.now())
                .status(DispatchStatus.AUTHORIZED)
                .remarks("Authorized dispatch for " + so.getSoNumber())
                .deliveredBy(approver)
                .authorizedBy(approver)
                .authorizedAt(LocalDateTime.now())
                .createdAt(LocalDateTime.now())
                .build();

        for (SalesOrderItem soItem : so.getItems()) {
            dispatch.addItem(SalesDeliveryItem.builder()
                    .salesOrderItem(soItem)
                    .product(soItem.getProduct())
                    .deliveredQuantity(soItem.getPendingQuantity())
                    .pickedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .packed(false)
                    .build());
        }
        return salesDeliveryRepository.saveAndFlush(dispatch);
    }

    // =========================================================================
    // Stage 5 Step 3 & 4: Warehouse Dispatch Preparation (Pick/Pack) & Final Complete Dispatch
    // =========================================================================

    @Transactional(readOnly = true)
    public PageResponse<SalesDeliveryResponse> listDispatches(
            DispatchStatus status, String search, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<SalesDeliveryResponse> res = salesDeliveryRepository.search(status, search, pageable)
                .map(sd -> {
                    Invoice inv = invoiceRepository.findBySalesDeliveryId(sd.getId()).orElse(null);
                    return toDeliveryResponse(sd, sd.getSalesOrder().getStatus(), inv);
                });
        return PageResponse.from(res);
    }

    @Transactional(readOnly = true)
    public SalesDeliveryResponse getDispatchById(Long dispatchId) {
        SalesDelivery sd = salesDeliveryRepository.findWithDetailsById(dispatchId)
                .orElseThrow(() -> new ResourceNotFoundException("DispatchOrder", "id", dispatchId));
        Invoice inv = invoiceRepository.findBySalesDeliveryId(sd.getId()).orElse(null);
        return toDeliveryResponse(sd, sd.getSalesOrder().getStatus(), inv);
    }

    @Transactional
    public SalesDeliveryResponse packDispatch(Long dispatchId, PackDispatchRequest request) {
        SalesDelivery sd = salesDeliveryRepository.findByIdForUpdate(dispatchId)
                .orElseThrow(() -> new ResourceNotFoundException("DispatchOrder", "id", dispatchId));
        if (sd.getStatus() != DispatchStatus.AUTHORIZED
                && sd.getStatus() != DispatchStatus.PICKING
                && sd.getStatus() != DispatchStatus.PACKING) {
            throw new InvalidStatusTransitionException(
                    "Only AUTHORIZED/PICKING/PACKING dispatches can be packed. Current status: " + sd.getStatus());
        }

        SalesOrder so = salesOrderRepository.findByIdForUpdate(sd.getSalesOrder().getId())
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", sd.getSalesOrder().getId()));
        if (so.getStatus() == SalesOrderStatus.COMPLETED
                || so.getStatus() == SalesOrderStatus.DELIVERED
                || salesDeliveryRepository.existsBySalesOrderIdAndStatusIn(so.getId(), List.of(DispatchStatus.DISPATCHED))) {
            throw new DuplicateResourceException("Sales order " + so.getSoNumber() + " has already been completely dispatched");
        }

        if (Boolean.FALSE.equals(request.getPaymentConfirmed())) {
            throw new BadRequestException("Payment confirmation is required before picking and packing");
        }

        com.erp.common.enums.InvoicePaymentStatus confirmedPaymentStatus = com.erp.common.enums.InvoicePaymentStatus.PAID;
        if (request.getPaymentStatus() != null && !request.getPaymentStatus().isBlank()) {
            try {
                confirmedPaymentStatus = com.erp.common.enums.InvoicePaymentStatus.valueOf(
                        request.getPaymentStatus().trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid payment status: " + request.getPaymentStatus());
            }
        }

        User actor = securityUtils.getCurrentUser();
        if (request.getPackageCount() != null) {
            sd.setPackageCount(request.getPackageCount());
        }
        if (request.getTransporterName() != null && !request.getTransporterName().isBlank()) {
            sd.setTransporterName(request.getTransporterName().trim());
        }
        if (request.getTrackingNumber() != null && !request.getTrackingNumber().isBlank()) {
            sd.setTrackingNumber(request.getTrackingNumber().trim());
        }
        if (request.getPackingRemarks() != null && !request.getPackingRemarks().isBlank()) {
            sd.setPackingRemarks(request.getPackingRemarks().trim());
        }

        String paymentTag = "PAYMENT_STATUS:" + confirmedPaymentStatus.name();
        String payNote = (request.getPaymentRemarks() != null && !request.getPaymentRemarks().isBlank())
                ? paymentTag + " | " + request.getPaymentRemarks().trim()
                : paymentTag;
        sd.setRemarks(payNote.length() > 500 ? payNote.substring(0, 500) : payNote);

        sd.setPackedBy(actor);
        sd.setPackedAt(LocalDateTime.now());
        sd.setStatus(DispatchStatus.READY_TO_DISPATCH);

        for (SalesDeliveryItem item : sd.getItems()) {
            item.setPickedQuantity(item.getDeliveredQuantity());
            item.setPacked(true);
        }

        so.setStatus(SalesOrderStatus.DISPATCH_IN_PROGRESS);
        salesOrderRepository.save(so);
        salesDeliveryRepository.save(sd);

        auditService.log("WAREHOUSE", "PACK_DISPATCH", "DISPATCH_ORDER", sd.getId(), sd.getDeliveryNumber(),
                String.format("Payment verified (%s) & picked/packed %s — marked READY_TO_DISPATCH",
                        confirmedPaymentStatus.name(), sd.getDeliveryNumber()),
                actor);

        return getDispatchById(sd.getId());
    }

    /**
     * Stage 5 Step 4 & Stage 6: Final Complete Dispatch Confirmation (NO PARTIAL DISPATCH) + Auto Idempotent Tax Invoice.
     */
    @Transactional
    public SalesDeliveryResponse confirmDispatch(Long dispatchId, String remarks) {
        return confirmDispatch(dispatchId, remarks, true, null, null, null, null, null, null, null);
    }

    @Transactional
    public SalesDeliveryResponse confirmDispatch(
            Long dispatchId,
            String remarks,
            Boolean paymentConfirmed,
            String paymentStatusRaw,
            String paymentMode,
            String paymentReference,
            Integer packageCount,
            String transporterName,
            String trackingNumber,
            String packingRemarks) {
        if (Boolean.FALSE.equals(paymentConfirmed)) {
            throw new BadRequestException("Payment confirmation is required before completing dispatch");
        }
        if (packageCount != null && packageCount < 1) {
            throw new BadRequestException("Package / Box count must be at least 1");
        }

        SalesDelivery sd = salesDeliveryRepository.findByIdForUpdate(dispatchId)
                .orElseThrow(() -> new ResourceNotFoundException("DispatchOrder", "id", dispatchId));

        // Resolve payment status: explicit param overrides payment status confirmed during Pick & Pack
        com.erp.common.enums.InvoicePaymentStatus resolvedPaymentStatus = extractPaymentStatusFromRemarks(sd.getRemarks());
        if (paymentStatusRaw != null && !paymentStatusRaw.isBlank()) {
            try {
                resolvedPaymentStatus = com.erp.common.enums.InvoicePaymentStatus.valueOf(paymentStatusRaw.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid payment status: " + paymentStatusRaw);
            }
        }

        if (packageCount != null) {
            sd.setPackageCount(packageCount);
        } else if (sd.getPackageCount() == null) {
            sd.setPackageCount(1);
        }
        if (transporterName != null && !transporterName.isBlank()) {
            sd.setTransporterName(transporterName.trim());
        }
        if (trackingNumber != null && !trackingNumber.isBlank()) {
            sd.setTrackingNumber(trackingNumber.trim());
        }
        if (packingRemarks != null && !packingRemarks.isBlank()) {
            sd.setPackingRemarks(packingRemarks.trim());
        }

        StringBuilder paymentDetailBuilder = new StringBuilder();
        if (paymentMode != null && !paymentMode.isBlank()) {
            paymentDetailBuilder.append("Mode: ").append(paymentMode.trim());
        }
        if (paymentReference != null && !paymentReference.isBlank()) {
            if (!paymentDetailBuilder.isEmpty()) paymentDetailBuilder.append(" | ");
            paymentDetailBuilder.append("Ref: ").append(paymentReference.trim());
        }
        String paymentDetails = paymentDetailBuilder.isEmpty() ? null : paymentDetailBuilder.toString();

        if (sd.getStatus() == DispatchStatus.DISPATCHED) {
            throw new DuplicateResourceException("Dispatch order " + sd.getDeliveryNumber() + " has already been confirmed and dispatched");
        }
        if (sd.getStatus() != DispatchStatus.READY_TO_DISPATCH && sd.getStatus() != DispatchStatus.AUTHORIZED) {
            throw new InvalidStatusTransitionException(
                    "Dispatch must be READY_TO_DISPATCH (packed) or AUTHORIZED before confirmation. Current status: " + sd.getStatus());
        }

        SalesOrder so = salesOrderRepository.findByIdForUpdate(sd.getSalesOrder().getId())
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", sd.getSalesOrder().getId()));
        if (so.getStatus() == SalesOrderStatus.COMPLETED
                || so.getStatus() == SalesOrderStatus.DELIVERED
                || salesDeliveryRepository.existsBySalesOrderIdAndStatusIn(so.getId(), List.of(DispatchStatus.DISPATCHED))) {
            throw new DuplicateResourceException("Sales order " + so.getSoNumber() + " has already been completely dispatched");
        }
        if (!Boolean.TRUE.equals(so.getDispatchApproved())) {
            throw new InvalidStatusTransitionException("Dispatch authorization is not valid for " + so.getSoNumber());
        }

        // Strict business rule: ALL sales order items & complete quantities must be dispatched together!
        if (sd.getItems().size() != so.getItems().size()) {
            throw new BadRequestException("Partial dispatch is prohibited: all sales order items must be dispatched together");
        }
        for (SalesDeliveryItem sdItem : sd.getItems()) {
            SalesOrderItem soItem = sdItem.getSalesOrderItem();
            if (sdItem.getDeliveredQuantity().compareTo(soItem.getPendingQuantity()) != 0) {
                throw new BadRequestException(String.format(
                        "Partial dispatch is prohibited for '%s': dispatch qty (%s) must match complete pending qty (%s)",
                        soItem.getProduct().getName(), sdItem.getDeliveredQuantity(), soItem.getPendingQuantity()));
            }
            if (!Boolean.TRUE.equals(sdItem.getPacked())) {
                sdItem.setPickedQuantity(sdItem.getDeliveredQuantity());
                sdItem.setPacked(true);
            }
        }

        User actor = securityUtils.getCurrentUser();
        Map<Long, BigDecimal> reservedConsumedByItemId = new HashMap<>();

        for (SalesDeliveryItem sdItem : sd.getItems()) {
            SalesOrderItem soItem = sdItem.getSalesOrderItem();
            BigDecimal deliverQty = sdItem.getDeliveredQuantity().setScale(4, RoundingMode.HALF_UP);
            BigDecimal reservedPortion = soItem.getReservedQuantity().min(deliverQty).setScale(4, RoundingMode.HALF_UP);
            reservedConsumedByItemId.put(soItem.getId(), reservedPortion);

            soItem.setDeliveredQuantity(soItem.getDeliveredQuantity().add(deliverQty).setScale(4, RoundingMode.HALF_UP));
            soItem.setPendingQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
            soItem.setReservedQuantity(soItem.getReservedQuantity().subtract(reservedPortion).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP));
        }

        List<SalesDeliveryItem> sortedItems = sd.getItems().stream()
                .sorted(Comparator.comparing(i -> i.getProduct().getId()))
                .toList();

        for (SalesDeliveryItem sdItem : sortedItems) {
            BigDecimal reservedPortion = reservedConsumedByItemId.getOrDefault(sdItem.getSalesOrderItem().getId(), BigDecimal.ZERO);
            inventoryService.deliverSalesStock(
                    sdItem.getProduct(),
                    so.getWarehouse(),
                    sdItem.getDeliveredQuantity(),
                    reservedPortion,
                    StockTransactionType.SALES_OUT,
                    StockReferenceType.SALES_DELIVERY,
                    sd.getId(),
                    "Complete dispatch " + sd.getDeliveryNumber() + " for SO " + so.getSoNumber(),
                    actor);
        }

        sd.setStatus(DispatchStatus.DISPATCHED);
        sd.setDeliveryDate(LocalDate.now());
        sd.setDeliveredBy(actor);
        sd.setDispatchedAt(LocalDateTime.now());
        if (remarks != null && !remarks.isBlank()) {
            sd.setRemarks(remarks.trim());
        }
        salesDeliveryRepository.saveAndFlush(sd);

        so.setStatus(SalesOrderStatus.COMPLETED);
        salesOrderRepository.save(so);

        // Stage 6: Automatic Idempotent Sales Tax Invoice Generation with confirmed payment status
        Invoice generatedInvoice = invoiceService.generateForDelivery(so, sd, actor, resolvedPaymentStatus, paymentDetails);

        auditService.log("WAREHOUSE", "CONFIRM_FINAL_DISPATCH", "DISPATCH_ORDER", sd.getId(), sd.getDeliveryNumber(),
                String.format("Complete dispatch confirmed for %s -> COMPLETED. Payment: %s%s. Auto-generated Invoice %s (Total: %s)",
                        so.getSoNumber(),
                        resolvedPaymentStatus.name(),
                        paymentDetails != null ? " (" + paymentDetails + ")" : "",
                        generatedInvoice.getInvoiceNumber(),
                        generatedInvoice.getGrandTotal()),
                actor);

        notificationService.notifyRoles(
                List.of(RoleName.ADMIN, RoleName.MANAGER),
                "Order Dispatched & Tax Invoice Generated",
                String.format("%s completely dispatched (%s) by %s. Sales Order COMPLETED & Invoice %s generated (%s).",
                        so.getSoNumber(), sd.getDeliveryNumber(), actor.getUsername(),
                        generatedInvoice.getInvoiceNumber(), generatedInvoice.getGrandTotal()),
                "INVOICE_GENERATED",
                NOTIF_REF_SALES_ORDER,
                so.getId(),
                "INFO",
                actor
        );
        if (so.getCreatedBy() != null && !so.getCreatedBy().getId().equals(actor.getId())) {
            notificationService.notifyUser(
                    so.getCreatedBy(),
                    "Order Completed & Invoice Generated",
                    String.format("%s dispatched (%s) and marked COMPLETED. Invoice %s is ready.",
                            so.getSoNumber(), sd.getDeliveryNumber(), generatedInvoice.getInvoiceNumber()),
                    "INVOICE_GENERATED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "INFO",
                    actor
            );
        }

        return getDispatchById(sd.getId());
    }

    @Transactional
    public SalesDeliveryResponse deliver(Long id, SalesDeliveryRequest request) {
        if (securityUtils.isSalesOnly()) {
            throw new AccessDeniedException(
                    "Sales users cannot change status or deliver an order after submission. Please coordinate with Warehouse, Manager, or Admin.");
        }

        if (request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank()) {
            String key = request.getIdempotencyKey().trim();
            if (salesDeliveryRepository.existsByIdempotencyKey(key)) {
                throw new DuplicateResourceException("Duplicate sales delivery detected for idempotencyKey: " + key);
            }
        }

        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getStatus() == SalesOrderStatus.COMPLETED
                || so.getStatus() == SalesOrderStatus.DELIVERED
                || salesDeliveryRepository.existsBySalesOrderIdAndStatusIn(so.getId(), List.of(DispatchStatus.DISPATCHED))) {
            throw new DuplicateResourceException("Sales order " + so.getSoNumber() + " has already been completely dispatched");
        }

        // Reuse the existing AUTHORIZED / READY_TO_DISPATCH Warehouse Dispatch Order instead of creating a duplicate!
        Optional<SalesDelivery> existingAuthorized = salesDeliveryRepository.findFirstBySalesOrderIdAndStatusInOrderByIdAsc(
                so.getId(),
                List.of(DispatchStatus.READY_TO_DISPATCH, DispatchStatus.AUTHORIZED, DispatchStatus.PACKING, DispatchStatus.PICKING));
        if (existingAuthorized.isPresent()) {
            return confirmDispatch(existingAuthorized.get().getId(), request.getRemarks());
        }

        boolean eligibleStatus = so.getStatus() == SalesOrderStatus.READY_FOR_DISPATCH
                || so.getStatus() == SalesOrderStatus.DISPATCH_APPROVED
                || so.getStatus() == SalesOrderStatus.DISPATCH_IN_PROGRESS
                || so.getStatus() == SalesOrderStatus.CONFIRMED;

        if (!eligibleStatus || !Boolean.TRUE.equals(so.getDispatchApproved())) {
            throw new InvalidStatusTransitionException(
                    "Sales order must be approved for dispatch by Manager/Admin before Warehouse can dispatch. Current status: " + so.getStatus());
        }

        // Strict business rule: ALL products and complete order quantities must be dispatched together (no partial dispatch)
        if (request.getItems().size() != so.getItems().size()) {
            throw new BadRequestException("Partial dispatch is prohibited: all sales order items must be dispatched together");
        }
        for (SalesDeliveryRequest.DeliverItemRequest reqItem : request.getItems()) {
            SalesOrderItem soItem = so.getItems().stream()
                    .filter(i -> i.getId().equals(reqItem.getSalesOrderItemId()))
                    .findFirst().orElse(null);
            if (soItem != null && reqItem.getDeliveredQuantity().setScale(4, RoundingMode.HALF_UP).compareTo(soItem.getPendingQuantity()) != 0) {
                throw new BadRequestException(String.format(
                        "Partial dispatch is prohibited for '%s': must dispatch complete quantity (%s)",
                        soItem.getProduct().getName(), soItem.getPendingQuantity()));
            }
        }

        User actor = securityUtils.getCurrentUser();
        Map<Long, SalesOrderItem> soItemMap = so.getItems().stream()
                .collect(Collectors.toMap(SalesOrderItem::getId, Function.identity()));

        Set<Long> seenItemIds = new HashSet<>();
        SalesDelivery delivery = SalesDelivery.builder()
                .deliveryNumber(DocumentNumberGenerator.generate("DEL"))
                .idempotencyKey((request.getIdempotencyKey() != null && !request.getIdempotencyKey().isBlank())
                        ? request.getIdempotencyKey().trim() : null)
                .salesOrder(so)
                .warehouse(so.getWarehouse())
                .deliveryDate(request.getDeliveryDate() != null ? request.getDeliveryDate() : LocalDate.now())
                .remarks(request.getRemarks())
                .deliveredBy(actor)
                .createdAt(LocalDateTime.now())
                .build();

        Map<Long, BigDecimal> reservedConsumedByItemId = new HashMap<>();

        for (SalesDeliveryRequest.DeliverItemRequest reqItem : request.getItems()) {
            if (!seenItemIds.add(reqItem.getSalesOrderItemId())) {
                throw new BadRequestException("Duplicate sales order item ID in delivery request: " + reqItem.getSalesOrderItemId());
            }

            SalesOrderItem soItem = soItemMap.get(reqItem.getSalesOrderItemId());
            if (soItem == null) {
                throw new BadRequestException("Sales order item ID " + reqItem.getSalesOrderItemId()
                        + " does not belong to sales order " + so.getSoNumber());
            }

            BigDecimal deliverQty = reqItem.getDeliveredQuantity().setScale(4, RoundingMode.HALF_UP);
            if (deliverQty.compareTo(soItem.getPendingQuantity()) > 0) {
                throw new BadRequestException(String.format(
                        "Cannot deliver %s of '%s': exceeds pending quantity %s",
                        deliverQty, soItem.getProduct().getName(), soItem.getPendingQuantity()));
            }

            BigDecimal reservedPortion = soItem.getReservedQuantity().min(deliverQty).setScale(4, RoundingMode.HALF_UP);
            reservedConsumedByItemId.put(soItem.getId(), reservedPortion);

            soItem.setDeliveredQuantity(soItem.getDeliveredQuantity().add(deliverQty).setScale(4, RoundingMode.HALF_UP));
            soItem.setPendingQuantity(soItem.getOrderedQuantity().subtract(soItem.getDeliveredQuantity()).setScale(4, RoundingMode.HALF_UP));
            soItem.setReservedQuantity(soItem.getReservedQuantity().subtract(reservedPortion).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP));

            SalesDeliveryItem sdItem = SalesDeliveryItem.builder()
                    .salesOrderItem(soItem)
                    .product(soItem.getProduct())
                    .deliveredQuantity(deliverQty)
                    .build();
            delivery.addItem(sdItem);
        }

        SalesDelivery savedDelivery = salesDeliveryRepository.saveAndFlush(delivery);

        List<SalesDeliveryItem> sortedDeliveryItems = savedDelivery.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                .toList();

        for (SalesDeliveryItem sdItem : sortedDeliveryItems) {
            BigDecimal reservedPortion = reservedConsumedByItemId.getOrDefault(
                    sdItem.getSalesOrderItem().getId(), BigDecimal.ZERO);
            inventoryService.deliverSalesStock(
                    sdItem.getProduct(),
                    so.getWarehouse(),
                    sdItem.getDeliveredQuantity(),
                    reservedPortion,
                    StockTransactionType.SALES_OUT,
                    StockReferenceType.SALES_DELIVERY,
                    savedDelivery.getId(),
                    "Delivered against SO " + so.getSoNumber() + " (DEL " + savedDelivery.getDeliveryNumber() + ")",
                    actor);
        }

        boolean allDelivered = so.getItems().stream()
                .allMatch(item -> item.getPendingQuantity().compareTo(BigDecimal.ZERO) == 0);
        so.setStatus(allDelivered ? SalesOrderStatus.COMPLETED : SalesOrderStatus.PARTIALLY_DELIVERED);
        salesOrderRepository.save(so);

        // Automatically generate a persisted Tax Invoice upon successful dispatch
        Invoice generatedInvoice = invoiceService.generateForDelivery(so, savedDelivery, actor);

        notificationService.notifyRoles(
                List.of(RoleName.ADMIN, RoleName.MANAGER),
                "Order Dispatched & Invoice Generated",
                String.format("%s dispatched by %s (%s). Invoice %s generated for %s (Total: %s).",
                        so.getSoNumber(), actor.getUsername(), savedDelivery.getDeliveryNumber(),
                        generatedInvoice.getInvoiceNumber(), so.getCustomer().getName(), generatedInvoice.getGrandTotal()),
                "INVOICE_GENERATED",
                NOTIF_REF_SALES_ORDER,
                so.getId(),
                "INFO",
                actor
        );
        if (so.getCreatedBy() != null && !so.getCreatedBy().getId().equals(actor.getId())) {
            notificationService.notifyUser(
                    so.getCreatedBy(),
                    "Sales Order Dispatched & Invoiced",
                    String.format("%s has been dispatched (%s) and Invoice %s generated.",
                            so.getSoNumber(), savedDelivery.getDeliveryNumber(), generatedInvoice.getInvoiceNumber()),
                    "INVOICE_GENERATED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "INFO",
                    actor
            );
        }

        return toDeliveryResponse(savedDelivery, so.getStatus(), generatedInvoice);
    }

    @Transactional
    public SalesOrderResponse cancel(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));
        enforceSalesOwnerAccess(so);

        if (securityUtils.isSalesOnly() && so.getStatus() != SalesOrderStatus.DRAFT) {
            throw new AccessDeniedException(
                    "Sales users cannot change the status of a confirmed order. Request deletion approval from a Manager or Admin.");
        }

        if (isOrderDispatched(so) || so.getStatus() == SalesOrderStatus.DELETED) {
            throw new InvalidStatusTransitionException("Cannot cancel a sales order that is dispatched, completed, or deleted");
        }
        if (so.getStatus() == SalesOrderStatus.CANCELLED) {
            throw new InvalidStatusTransitionException("Sales order is already cancelled");
        }

        releaseOrderReservations(so);
        so.setStatus(SalesOrderStatus.CANCELLED);
        salesOrderRepository.save(so);
        return toResponse(findWithDetails(so.getId()), true);
    }

    @Transactional
    public SalesOrderResponse requestDelete(Long id, DeleteSalesOrderRequest request) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));
        enforceSalesOwnerAccess(so);

        if (so.getStatus() == SalesOrderStatus.DRAFT) {
            throw new BadRequestException("DRAFT orders do not require approval and can be deleted directly");
        }
        if (so.getStatus() == SalesOrderStatus.DELETED) {
            throw new InvalidStatusTransitionException("Sales order is already deleted");
        }
        if (isOrderDispatched(so)) {
            throw new InvalidStatusTransitionException("Cannot request deletion for an order that has already been dispatched (" + so.getStatus() + ")");
        }
        if (so.getDeleteRequestStatus() == DeleteRequestStatus.PENDING) {
            throw new BadRequestException("A deletion approval request is already pending for order " + so.getSoNumber());
        }

        User actor = securityUtils.getCurrentUser();
        so.setDeleteRequested(true);
        so.setDeleteRequestStatus(DeleteRequestStatus.PENDING);
        so.setDeleteReason(request.getReason().trim());
        so.setDeleteRequestedBy(actor);
        so.setDeleteRequestedAt(LocalDateTime.now());
        so.setDeleteReviewedBy(null);
        so.setDeleteReviewedAt(null);
        salesOrderRepository.save(so);

        notificationService.notifyRoles(
                List.of(RoleName.ADMIN, RoleName.MANAGER),
                "Sales Order Delete Approval Required",
                String.format("%s requested deletion of %s (%s). Reason: %s",
                        actor.getUsername(), so.getSoNumber(), so.getCustomer().getName(), request.getReason().trim()),
                "SALES_DELETE_REQUEST",
                NOTIF_REF_SALES_ORDER,
                so.getId(),
                "PENDING",
                actor
        );

        return toResponse(findWithDetails(so.getId()), true);
    }

    @Transactional
    public void deleteOrder(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));
        enforceSalesOwnerAccess(so);

        // DRAFT orders deleted before confirmation require no approval and are hard-deleted (excluded from tracking/reports)
        if (so.getStatus() == SalesOrderStatus.DRAFT) {
            salesOrderRepository.delete(so);
            return;
        }

        if (securityUtils.isSalesOnly()) {
            throw new AccessDeniedException(
                    "Confirmed orders cannot be deleted directly by Sales. Please submit a deletion approval request to Manager/Admin.");
        }

        approveDeleteInternal(so);
    }

    @Transactional
    public SalesOrderResponse approveDelete(Long id) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getStatus() == SalesOrderStatus.DRAFT) {
            salesOrderRepository.delete(so);
            return null;
        }

        approveDeleteInternal(so);
        return toResponse(findWithDetails(so.getId()), true);
    }

    private void approveDeleteInternal(SalesOrder so) {
        if (so.getStatus() == SalesOrderStatus.DELETED) {
            throw new InvalidStatusTransitionException("Sales order is already deleted");
        }
        if (isOrderDispatched(so)) {
            throw new InvalidStatusTransitionException("Cannot delete a sales order that has already been dispatched (" + so.getStatus() + ")");
        }

        User reviewer = securityUtils.getCurrentUser();
        User requester = so.getDeleteRequestedBy() != null ? so.getDeleteRequestedBy() : so.getCreatedBy();

        releaseOrderReservations(so);
        // Keep permanent audit record of confirmed orders deleted after approval
        so.setStatus(SalesOrderStatus.DELETED);
        so.setDeleted(true);
        so.setDeleteRequested(false);
        so.setDeleteRequestStatus(DeleteRequestStatus.APPROVED);
        so.setDeleteReviewedBy(reviewer);
        so.setDeleteReviewedAt(LocalDateTime.now());
        salesOrderRepository.save(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "APPROVED");
        if (requester != null && !requester.getId().equals(reviewer.getId())) {
            notificationService.notifyUser(
                    requester,
                    "Sales Order Deletion Approved",
                    String.format("%s approved deletion of %s. Order is marked DELETED for audit tracking and reserved stock was released.",
                            reviewer.getUsername(), so.getSoNumber()),
                    "SALES_DELETE_APPROVED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "APPROVED",
                    reviewer
            );
        }
    }

    @Transactional
    public SalesOrderResponse rejectDelete(Long id, String remarks) {
        SalesOrder so = salesOrderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));

        if (so.getDeleteRequestStatus() != DeleteRequestStatus.PENDING) {
            throw new BadRequestException("No pending deletion request found for order " + so.getSoNumber());
        }

        User reviewer = securityUtils.getCurrentUser();
        User requester = so.getDeleteRequestedBy();

        so.setDeleteRequested(false);
        so.setDeleteRequestStatus(DeleteRequestStatus.REJECTED);
        so.setDeleteReviewedBy(reviewer);
        so.setDeleteReviewedAt(LocalDateTime.now());
        salesOrderRepository.save(so);

        notificationService.resolvePendingNotifications(NOTIF_REF_SALES_ORDER, so.getId(), "REJECTED");
        if (requester != null && !requester.getId().equals(reviewer.getId())) {
            String suffix = (remarks != null && !remarks.isBlank()) ? " Remarks: " + remarks.trim() : "";
            notificationService.notifyUser(
                    requester,
                    "Sales Order Deletion Rejected",
                    String.format("%s rejected deletion request for %s.%s",
                            reviewer.getUsername(), so.getSoNumber(), suffix),
                    "SALES_DELETE_REJECTED",
                    NOTIF_REF_SALES_ORDER,
                    so.getId(),
                    "REJECTED",
                    reviewer
            );
        }

        return toResponse(findWithDetails(so.getId()), true);
    }

    @Transactional(readOnly = true)
    public List<SalesDeliveryResponse> getDeliveriesBySalesOrder(Long soId) {
        SalesOrder so = findWithDetails(soId);
        enforceSalesOwnerAccess(so);
        return salesDeliveryRepository.findBySalesOrderIdOrderByCreatedAtDesc(soId).stream()
                .map(sd -> toDeliveryResponse(sd, so.getStatus(), invoiceRepository.findBySalesDeliveryId(sd.getId()).orElse(null)))
                .toList();
    }

    private boolean isOrderDispatched(SalesOrder so) {
        if (so.getStatus() == SalesOrderStatus.COMPLETED
                || so.getStatus() == SalesOrderStatus.DELIVERED
                || so.getStatus() == SalesOrderStatus.PARTIALLY_DELIVERED
                || so.getStatus() == SalesOrderStatus.DISPATCH_IN_PROGRESS) {
            return true;
        }
        return salesDeliveryRepository.existsBySalesOrderIdAndStatusIn(
                so.getId(), List.of(DispatchStatus.DISPATCHED));
    }

    private void releaseOrderReservations(SalesOrder so) {
        if (so.getStatus() == SalesOrderStatus.CONFIRMED
                || so.getStatus() == SalesOrderStatus.IN_PRODUCTION
                || so.getStatus() == SalesOrderStatus.READY_FOR_DISPATCH) {
            List<SalesOrderItem> sortedItems = so.getItems().stream()
                    .sorted(Comparator.comparing(item -> item.getProduct().getId()))
                    .toList();
            for (SalesOrderItem item : sortedItems) {
                if (item.getReservedQuantity().compareTo(BigDecimal.ZERO) > 0) {
                    inventoryService.releaseReservedStock(item.getProduct(), so.getWarehouse(), item.getReservedQuantity());
                    item.setReservedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
                }
            }
        }
    }

    private void enforceSalesOwnerAccess(SalesOrder so) {
        if (securityUtils.isSalesOnly() && !so.getCreatedBy().getId().equals(securityUtils.getCurrentUserId())) {
            throw new AccessDeniedException("Sales users can only access their own sales orders");
        }
    }

    private com.erp.common.enums.InvoicePaymentStatus extractPaymentStatusFromRemarks(String remarks) {
        if (remarks == null || remarks.isBlank()) {
            return com.erp.common.enums.InvoicePaymentStatus.UNPAID;
        }
        String prefix = "PAYMENT_STATUS:";
        int idx = remarks.indexOf(prefix);
        if (idx < 0) {
            return com.erp.common.enums.InvoicePaymentStatus.UNPAID;
        }
        String after = remarks.substring(idx + prefix.length()).trim();
        int sep = after.indexOf('|');
        String token = (sep >= 0 ? after.substring(0, sep) : after).trim().toUpperCase();
        try {
            return com.erp.common.enums.InvoicePaymentStatus.valueOf(token);
        } catch (IllegalArgumentException ex) {
            return com.erp.common.enums.InvoicePaymentStatus.UNPAID;
        }
    }

    private void validateDatesForCreate(LocalDate orderDate, LocalDate expectedDeliveryDate, LocalDate today) {
        if (orderDate == null || !orderDate.equals(today)) {
            throw new BadRequestException("Sales order date must be today's date (" + today + ")");
        }
        if (expectedDeliveryDate != null && expectedDeliveryDate.isBefore(today)) {
            throw new BadRequestException("Expected delivery date cannot be a previous date (must be " + today + " or later)");
        }
    }

    private void validateDatesForUpdate(LocalDate existingOrderDate, LocalDate expectedDeliveryDate) {
        LocalDate today = LocalDate.now();
        if (expectedDeliveryDate != null && expectedDeliveryDate.isBefore(today)) {
            throw new BadRequestException("Expected delivery date cannot be a previous date (must be " + today + " or later)");
        }
        if (expectedDeliveryDate != null && existingOrderDate != null && expectedDeliveryDate.isBefore(existingOrderDate)) {
            throw new BadRequestException("Expected delivery date cannot be before order date");
        }
    }

    private void populateItemsAndTotals(SalesOrder so, List<SalesOrderRequest.SalesOrderItemRequest> reqItems) {
        Set<Long> seenProducts = new HashSet<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;

        for (SalesOrderRequest.SalesOrderItemRequest itemReq : reqItems) {
            if (!seenProducts.add(itemReq.getProductId())) {
                throw new BadRequestException("Duplicate product ID in sales order items: " + itemReq.getProductId());
            }
            Product product = productService.findEntity(itemReq.getProductId());
            if (!Boolean.TRUE.equals(product.getActive())) {
                throw new BadRequestException("Cannot sell inactive product: " + product.getName());
            }
            if (product.getProductType() != ProductType.FINISHED_GOOD) {
                throw new BadRequestException("Only FINISHED_GOOD products can be added to sales orders. '"
                        + product.getName() + "' is of type " + product.getProductType());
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

            SalesOrderItem item = SalesOrderItem.builder()
                    .product(product)
                    .orderedQuantity(qty)
                    .deliveredQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .pendingQuantity(qty)
                    .reservedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                    .unitPrice(unitPrice)
                    .taxPercentage(taxPct)
                    .lineTotal(lineTotal)
                    .build();
            so.addItem(item);
        }

        so.setSubtotal(subtotal.setScale(2, RoundingMode.HALF_UP));
        so.setTaxAmount(totalTax.setScale(2, RoundingMode.HALF_UP));
        so.setGrandTotal(subtotal.add(totalTax).setScale(2, RoundingMode.HALF_UP));
    }

    private SalesOrder findWithDetails(Long id) {
        return salesOrderRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("SalesOrder", "id", id));
    }

    public SalesOrderResponse toResponse(SalesOrder so, boolean includeItems) {
        List<SalesOrderResponse.SalesOrderItemResponse> itemResponses = includeItems
                ? so.getItems().stream().map(item -> SalesOrderResponse.SalesOrderItemResponse.builder()
                        .id(item.getId())
                        .productId(item.getProduct().getId())
                        .productCode(item.getProduct().getProductCode())
                        .productName(item.getProduct().getName())
                        .unitSymbol(item.getProduct().getUnit().getSymbol())
                        .orderedQuantity(item.getOrderedQuantity())
                        .deliveredQuantity(item.getDeliveredQuantity())
                        .pendingQuantity(item.getPendingQuantity())
                        .reservedQuantity(item.getReservedQuantity())
                        .unitPrice(item.getUnitPrice())
                        .taxPercentage(item.getTaxPercentage())
                        .lineTotal(item.getLineTotal())
                        .build()).toList()
                : null;

        List<String> linkedProds = includeItems
                ? productionOrderRepository.findBySalesOrderIdOrderByIdAsc(so.getId()).stream()
                        .map(ProductionOrder::getProductionOrderNumber)
                        .toList()
                : null;
        List<String> linkedPos = includeItems
                ? purchaseOrderRepository.findBySalesOrderIdOrderByIdDesc(so.getId()).stream()
                        .map(PurchaseOrder::getPoNumber)
                        .toList()
                : null;
        List<String> linkedInvs = includeItems
                ? invoiceRepository.findBySalesOrderIdOrderByCreatedAtDesc(so.getId()).stream()
                        .map(Invoice::getInvoiceNumber)
                        .toList()
                : null;

        return SalesOrderResponse.builder()
                .id(so.getId())
                .soNumber(so.getSoNumber())
                .customerId(so.getCustomer().getId())
                .customerCode(so.getCustomer().getCustomerCode())
                .customerName(so.getCustomer().getName())
                .warehouseId(so.getWarehouse().getId())
                .warehouseCode(so.getWarehouse().getWarehouseCode())
                .warehouseName(so.getWarehouse().getName())
                .orderDate(so.getOrderDate())
                .expectedDeliveryDate(so.getExpectedDeliveryDate())
                .status(so.getStatus())
                .subtotal(so.getSubtotal())
                .taxAmount(so.getTaxAmount())
                .grandTotal(so.getGrandTotal())
                .remarks(so.getRemarks())
                .deleteRequested(so.getDeleteRequested())
                .deleteRequestStatus(so.getDeleteRequestStatus())
                .deleteReason(so.getDeleteReason())
                .deleteRequestedByUsername(so.getDeleteRequestedBy() != null ? so.getDeleteRequestedBy().getUsername() : null)
                .deleteRequestedAt(so.getDeleteRequestedAt())
                .deleteReviewedByUsername(so.getDeleteReviewedBy() != null ? so.getDeleteReviewedBy().getUsername() : null)
                .deleteReviewedAt(so.getDeleteReviewedAt())
                .editRequested(so.getEditRequested())
                .editRequestStatus(so.getEditRequestStatus())
                .editReason(so.getEditReason())
                .editRequestedByUsername(so.getEditRequestedBy() != null ? so.getEditRequestedBy().getUsername() : null)
                .editRequestedAt(so.getEditRequestedAt())
                .editReviewedByUsername(so.getEditReviewedBy() != null ? so.getEditReviewedBy().getUsername() : null)
                .editReviewedAt(so.getEditReviewedAt())
                .createdByUsername(so.getCreatedBy().getUsername())
                .confirmedByUsername(so.getConfirmedBy() != null ? so.getConfirmedBy().getUsername() : null)
                .confirmedAt(so.getConfirmedAt())
                .approvedByUsername(so.getApprovedBy() != null ? so.getApprovedBy().getUsername() : null)
                .approvedAt(so.getApprovedAt())
                .rejectedByUsername(so.getRejectedBy() != null ? so.getRejectedBy().getUsername() : null)
                .rejectedAt(so.getRejectedAt())
                .rejectionReason(so.getRejectionReason())
                .dispatchApproved(so.getDispatchApproved())
                .dispatchApprovedByUsername(so.getDispatchApprovedBy() != null ? so.getDispatchApprovedBy().getUsername() : null)
                .dispatchApprovedAt(so.getDispatchApprovedAt())
                .createdAt(so.getCreatedAt())
                .updatedAt(so.getUpdatedAt())
                .linkedProductionOrderNumbers(linkedProds)
                .linkedPurchaseOrderNumbers(linkedPos)
                .linkedInvoiceNumbers(linkedInvs)
                .items(itemResponses)
                .build();
    }

    private SalesDeliveryResponse toDeliveryResponse(SalesDelivery sd, SalesOrderStatus soStatus, Invoice invoice) {
        List<SalesDeliveryResponse.SalesDeliveryItemResponse> itemResponses = sd.getItems().stream()
                .map(i -> SalesDeliveryResponse.SalesDeliveryItemResponse.builder()
                        .id(i.getId())
                        .salesOrderItemId(i.getSalesOrderItem().getId())
                        .productId(i.getProduct().getId())
                        .productCode(i.getProduct().getProductCode())
                        .productName(i.getProduct().getName())
                        .unitSymbol(i.getProduct().getUnit().getSymbol())
                        .deliveredQuantity(i.getDeliveredQuantity())
                        .pickedQuantity(i.getPickedQuantity())
                        .packed(i.getPacked())
                        .build())
                .toList();

        return SalesDeliveryResponse.builder()
                .id(sd.getId())
                .deliveryNumber(sd.getDeliveryNumber())
                .idempotencyKey(sd.getIdempotencyKey())
                .salesOrderId(sd.getSalesOrder().getId())
                .soNumber(sd.getSalesOrder().getSoNumber())
                .customerName(sd.getSalesOrder().getCustomer().getName())
                .salesOrderStatus(soStatus)
                .status(sd.getStatus())
                .invoiceId(invoice != null ? invoice.getId() : null)
                .invoiceNumber(invoice != null ? invoice.getInvoiceNumber() : null)
                .warehouseId(sd.getWarehouse().getId())
                .warehouseCode(sd.getWarehouse().getWarehouseCode())
                .warehouseName(sd.getWarehouse().getName())
                .deliveryDate(sd.getDeliveryDate())
                .packageCount(sd.getPackageCount())
                .transporterName(sd.getTransporterName())
                .trackingNumber(sd.getTrackingNumber())
                .packingRemarks(sd.getPackingRemarks())
                .remarks(sd.getRemarks())
                .authorizedByUsername(sd.getAuthorizedBy() != null ? sd.getAuthorizedBy().getUsername() : null)
                .authorizedAt(sd.getAuthorizedAt())
                .packedByUsername(sd.getPackedBy() != null ? sd.getPackedBy().getUsername() : null)
                .packedAt(sd.getPackedAt())
                .deliveredByUsername(sd.getDeliveredBy().getUsername())
                .dispatchedAt(sd.getDispatchedAt())
                .createdAt(sd.getCreatedAt())
                .items(itemResponses)
                .build();
    }
}
