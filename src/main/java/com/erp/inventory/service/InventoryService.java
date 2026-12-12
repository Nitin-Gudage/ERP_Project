package com.erp.inventory.service;

import com.erp.common.dto.PageResponse;
import com.erp.common.enums.ProductType;
import com.erp.common.enums.StockReferenceType;
import com.erp.common.enums.StockTransactionType;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.InsufficientStockException;
import com.erp.inventory.dto.*;
import com.erp.inventory.entity.Inventory;
import com.erp.inventory.repository.InventoryRepository;
import com.erp.product.entity.Product;
import com.erp.product.service.ProductService;
import com.erp.security.SecurityUtils;
import com.erp.stocktransaction.dto.StockTransactionResponse;
import com.erp.stocktransaction.entity.StockTransaction;
import com.erp.stocktransaction.service.StockTransactionService;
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
import java.time.LocalDateTime;
import java.util.List;

/**
 * Manages real-time warehouse stock levels and guarantees inventory accuracy.
 *
 * Key stock formula used everywhere in the ERP:
 *   availableQuantity = quantityOnHand - reservedQuantity
 *
 * Core operations:
 * - addStock()             : Increases on-hand stock (GRN receipt, QA-passed production, adjustment)
 * - deductAvailableStock() : Decreases free/unreserved stock (direct dispatch, adjustment)
 * - reserveStock()         : Locks stock for a Sales Order or Production Order
 * - releaseReservedStock() : Unlocks previously reserved stock (e.g., cancelled/rejected order)
 * - consumeReservedStock() : Deducts both on-hand and reserved stock when dispatching/issuing
 * - transferStock()        : Moves stock atomically between two warehouses without deadlocks
 *
 * Every movement automatically writes an immutable row in stock_transactions (audit ledger).
 */
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryRepository inventoryRepository;
    private final StockTransactionService stockTransactionService;
    private final ProductService productService;
    private final WarehouseService warehouseService;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public PageResponse<InventoryResponse> getInventory(
            Long warehouseId, Long productId, ProductType productType, String search,
            int page, int size, String sortBy, String sortDir) {
        ProductType effectiveType = productType;
        if (securityUtils.isSalesOnly()) {
            if (productType == ProductType.RAW_MATERIAL) {
                throw new AccessDeniedException("Sales users do not have access to raw material inventory");
            }
            effectiveType = ProductType.FINISHED_GOOD;
        }
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<InventoryResponse> result = inventoryRepository
                .search(warehouseId, productId, effectiveType, search, pageable)
                .map(this::toResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public List<InventoryResponse> getInventoryByProduct(Long productId) {
        Product product = productService.findEntity(productId);
        if (securityUtils.isSalesOnly() && product.getProductType() == ProductType.RAW_MATERIAL) {
            throw new AccessDeniedException("Sales users do not have access to raw material inventory");
        }
        return inventoryRepository.findByProductId(productId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LowStockItemResponse> getLowStockProducts(ProductType productType, String search) {
        List<Object[]> rawRows = inventoryRepository.findLowStockAggregates(productType, search);
        List<LowStockItemResponse> result = new java.util.ArrayList<>(rawRows.size());
        for (Object[] row : rawRows) {
            result.add(mapRowToLowStockItem(row));
        }
        return result;
    }

    /** Converts a raw SQL aggregate row into a readable LowStockItemResponse DTO. */
    private LowStockItemResponse mapRowToLowStockItem(Object[] row) {
        Long productId = (Long) row[0];
        String productCode = (String) row[1];
        String productName = (String) row[2];
        ProductType type = (ProductType) row[3];
        String unitSymbol = (String) row[4];
        BigDecimal minStock = (BigDecimal) row[5];
        BigDecimal onHand = (BigDecimal) row[6];
        BigDecimal reserved = (BigDecimal) row[7];
        BigDecimal available = (BigDecimal) row[8];

        // Shortage = how many more units are needed to reach the minimum reorder level
        BigDecimal shortage = minStock.subtract(available)
                .max(BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);

        return LowStockItemResponse.builder()
                .productId(productId)
                .productCode(productCode)
                .productName(productName)
                .productType(type)
                .unitSymbol(unitSymbol)
                .minimumStock(minStock)
                .totalQuantityOnHand(onHand)
                .totalReservedQuantity(reserved)
                .totalAvailableQuantity(available)
                .shortageQuantity(shortage)
                .build();
    }

    @Transactional(readOnly = true)
    public BigDecimal getAvailableQuantity(Long productId, Long warehouseId) {
        return inventoryRepository.findByProductIdAndWarehouseId(productId, warehouseId)
                .map(Inventory::getAvailableQuantity)
                .orElse(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
    }

    @Transactional
    public InventoryResponse adjustStock(StockAdjustmentRequest request) {
        BigDecimal qty = request.getQuantity().setScale(4, RoundingMode.HALF_UP);
        if (qty.compareTo(BigDecimal.ZERO) == 0) {
            throw new BadRequestException("Adjustment quantity cannot be zero");
        }

        Product product = productService.findEntity(request.getProductId());
        Warehouse warehouse = warehouseService.findActiveEntity(request.getWarehouseId());
        User actor = securityUtils.getCurrentUser();

        Inventory inventory;
        if (qty.compareTo(BigDecimal.ZERO) > 0) {
            inventory = addStock(product, warehouse, qty,
                    StockTransactionType.STOCK_ADJUSTMENT, StockReferenceType.STOCK_ADJUSTMENT,
                    null, request.getRemarks(), actor);
        } else {
            inventory = deductAvailableStock(product, warehouse, qty.abs(),
                    StockTransactionType.STOCK_ADJUSTMENT, StockReferenceType.STOCK_ADJUSTMENT,
                    null, request.getRemarks(), actor);
        }
        return toResponse(inventory);
    }

    @Transactional
    public StockTransferResponse transferStock(StockTransferRequest request) {
        if (request.getSourceWarehouseId().equals(request.getDestinationWarehouseId())) {
            throw new BadRequestException("Source and destination warehouses must be different");
        }

        BigDecimal qty = request.getQuantity().setScale(4, RoundingMode.HALF_UP);
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Transfer quantity must be greater than zero");
        }

        Product product = productService.findEntity(request.getProductId());
        Warehouse sourceWarehouse = warehouseService.findActiveEntity(request.getSourceWarehouseId());
        Warehouse destWarehouse = warehouseService.findActiveEntity(request.getDestinationWarehouseId());
        User actor = securityUtils.getCurrentUser();

        // Acquire locks in deterministic warehouse ID order to prevent deadlocks on concurrent opposite transfers
        Inventory sourceInv;
        Inventory destInv;
        if (sourceWarehouse.getId() < destWarehouse.getId()) {
            sourceInv = getOrCreateForUpdate(product, sourceWarehouse);
            destInv = getOrCreateForUpdate(product, destWarehouse);
        } else {
            destInv = getOrCreateForUpdate(product, destWarehouse);
            sourceInv = getOrCreateForUpdate(product, sourceWarehouse);
        }

        if (sourceInv.getAvailableQuantity().compareTo(qty) < 0) {
            throw new InsufficientStockException(String.format(
                    "Insufficient available stock of '%s' in warehouse '%s'. Available: %s, Requested: %s",
                    product.getName(), sourceWarehouse.getName(), sourceInv.getAvailableQuantity(), qty));
        }

        BigDecimal prevSource = sourceInv.getQuantityOnHand();
        sourceInv.setQuantityOnHand(prevSource.subtract(qty));
        sourceInv.recalculateAvailable();
        saveOrPrune(sourceInv);

        String remarksOut = (request.getRemarks() != null && !request.getRemarks().isBlank())
                ? request.getRemarks()
                : "Transfer to warehouse " + destWarehouse.getWarehouseCode();

        StockTransaction outTx = stockTransactionService.record(
                product, sourceWarehouse, StockTransactionType.STOCK_TRANSFER_OUT,
                qty.negate(), prevSource, sourceInv.getQuantityOnHand(),
                StockReferenceType.STOCK_TRANSFER, destWarehouse.getId(), remarksOut, actor);

        BigDecimal prevDest = destInv.getQuantityOnHand();
        destInv.setQuantityOnHand(prevDest.add(qty));
        destInv.recalculateAvailable();
        inventoryRepository.save(destInv);

        String remarksIn = (request.getRemarks() != null && !request.getRemarks().isBlank())
                ? request.getRemarks()
                : "Transfer from warehouse " + sourceWarehouse.getWarehouseCode();

        StockTransaction inTx = stockTransactionService.record(
                product, destWarehouse, StockTransactionType.STOCK_TRANSFER_IN,
                qty, prevDest, destInv.getQuantityOnHand(),
                StockReferenceType.STOCK_TRANSFER, sourceWarehouse.getId(), remarksIn, actor);

        return StockTransferResponse.builder()
                .productId(product.getId())
                .productCode(product.getProductCode())
                .productName(product.getName())
                .transferredQuantity(qty)
                .sourceInventory(toResponse(sourceInv))
                .destinationInventory(toResponse(destInv))
                .outTransactionNumber(outTx.getTransactionNumber())
                .inTransactionNumber(inTx.getTransactionNumber())
                .build();
    }

    @Transactional
    public Inventory addStock(
            Product product,
            Warehouse warehouse,
            BigDecimal quantity,
            StockTransactionType transactionType,
            StockReferenceType referenceType,
            Long referenceId,
            String remarks,
            User actor) {

        BigDecimal qty = quantity.setScale(4, RoundingMode.HALF_UP);
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Stock addition quantity must be positive");
        }

        Inventory inventory = getOrCreateForUpdate(product, warehouse);
        BigDecimal previousStock = inventory.getQuantityOnHand();
        inventory.setQuantityOnHand(previousStock.add(qty));
        inventory.recalculateAvailable();
        Inventory saved = inventoryRepository.save(inventory);

        stockTransactionService.record(
                product, warehouse, transactionType, qty,
                previousStock, saved.getQuantityOnHand(),
                referenceType, referenceId, remarks, actor);

        return saved;
    }

    @Transactional
    public Inventory deductAvailableStock(
            Product product,
            Warehouse warehouse,
            BigDecimal quantity,
            StockTransactionType transactionType,
            StockReferenceType referenceType,
            Long referenceId,
            String remarks,
            User actor) {

        BigDecimal qty = quantity.setScale(4, RoundingMode.HALF_UP);
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Stock deduction quantity must be positive");
        }

        Inventory inventory = inventoryRepository
                .findByProductIdAndWarehouseIdForUpdate(product.getId(), warehouse.getId())
                .orElseThrow(() -> new InsufficientStockException(String.format(
                        "Insufficient stock of '%s' in warehouse '%s'. Available: 0, Requested: %s",
                        product.getName(), warehouse.getName(), qty)));

        if (inventory.getAvailableQuantity().compareTo(qty) < 0) {
            throw new InsufficientStockException(String.format(
                    "Insufficient available stock of '%s' in warehouse '%s'. Available: %s, Requested: %s",
                    product.getName(), warehouse.getName(), inventory.getAvailableQuantity(), qty));
        }

        BigDecimal previousStock = inventory.getQuantityOnHand();
        inventory.setQuantityOnHand(previousStock.subtract(qty));
        inventory.recalculateAvailable();
        Inventory saved = saveOrPrune(inventory);

        stockTransactionService.record(
                product, warehouse, transactionType, qty.negate(),
                previousStock, saved.getQuantityOnHand(),
                referenceType, referenceId, remarks, actor);

        return saved;
    }

    @Transactional
    public Inventory reserveStock(Product product, Warehouse warehouse, BigDecimal quantity) {
        BigDecimal qty = quantity.setScale(4, RoundingMode.HALF_UP);
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Reservation quantity must be positive");
        }

        Inventory inventory = inventoryRepository
                .findByProductIdAndWarehouseIdForUpdate(product.getId(), warehouse.getId())
                .orElseThrow(() -> new InsufficientStockException(String.format(
                        "Insufficient stock to reserve '%s' in warehouse '%s'. Available: 0, Requested: %s",
                        product.getName(), warehouse.getName(), qty)));

        if (inventory.getAvailableQuantity().compareTo(qty) < 0) {
            throw new InsufficientStockException(String.format(
                    "Insufficient available stock to reserve '%s' in warehouse '%s'. Available: %s, Requested: %s",
                    product.getName(), warehouse.getName(), inventory.getAvailableQuantity(), qty));
        }

        inventory.setReservedQuantity(inventory.getReservedQuantity().add(qty));
        inventory.recalculateAvailable();
        return inventoryRepository.save(inventory);
    }

    @Transactional
    public Inventory releaseReservedStock(Product product, Warehouse warehouse, BigDecimal quantity) {
        BigDecimal qty = quantity.setScale(4, RoundingMode.HALF_UP);
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Release quantity must be positive");
        }

        Inventory inventory = inventoryRepository
                .findByProductIdAndWarehouseIdForUpdate(product.getId(), warehouse.getId())
                .orElseThrow(() -> new BadRequestException(String.format(
                        "No inventory record found for '%s' in warehouse '%s' to release reservation",
                        product.getName(), warehouse.getName())));

        if (inventory.getReservedQuantity().compareTo(qty) < 0) {
            throw new BadRequestException(String.format(
                    "Cannot release %s of '%s'; only %s is currently reserved",
                    qty, product.getName(), inventory.getReservedQuantity()));
        }

        inventory.setReservedQuantity(inventory.getReservedQuantity().subtract(qty));
        inventory.recalculateAvailable();
        return saveOrPrune(inventory);
    }

    @Transactional
    public BigDecimal reserveAvailableUpTo(Product product, Warehouse warehouse, BigDecimal requestedQuantity) {
        BigDecimal requested = requestedQuantity.setScale(4, RoundingMode.HALF_UP);
        if (requested.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }

        return inventoryRepository
                .findByProductIdAndWarehouseIdForUpdate(product.getId(), warehouse.getId())
                .map(inventory -> {
                    BigDecimal available = inventory.getAvailableQuantity().max(BigDecimal.ZERO);
                    BigDecimal toReserve = available.min(requested).setScale(4, RoundingMode.HALF_UP);
                    if (toReserve.compareTo(BigDecimal.ZERO) > 0) {
                        inventory.setReservedQuantity(inventory.getReservedQuantity().add(toReserve));
                        inventory.recalculateAvailable();
                        inventoryRepository.save(inventory);
                    }
                    return toReserve;
                })
                .orElse(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
    }

    @Transactional
    public Inventory deliverSalesStock(
            Product product,
            Warehouse warehouse,
            BigDecimal deliverQuantity,
            BigDecimal reservedPortion,
            StockTransactionType transactionType,
            StockReferenceType referenceType,
            Long referenceId,
            String remarks,
            User actor) {

        BigDecimal qty = deliverQuantity.setScale(4, RoundingMode.HALF_UP);
        BigDecimal reservedUsed = (reservedPortion == null ? BigDecimal.ZERO : reservedPortion)
                .min(qty)
                .max(BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal unreservedUsed = qty.subtract(reservedUsed).setScale(4, RoundingMode.HALF_UP);

        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Delivery quantity must be positive");
        }

        Inventory inventory = inventoryRepository
                .findByProductIdAndWarehouseIdForUpdate(product.getId(), warehouse.getId())
                .orElseThrow(() -> new InsufficientStockException(String.format(
                        "Insufficient stock to deliver '%s' from warehouse '%s'. Available: 0, Requested: %s",
                        product.getName(), warehouse.getName(), qty)));

        if (inventory.getQuantityOnHand().compareTo(qty) < 0
                || inventory.getReservedQuantity().compareTo(reservedUsed) < 0
                || inventory.getAvailableQuantity().compareTo(unreservedUsed) < 0) {
            throw new InsufficientStockException(String.format(
                    "Insufficient stock to deliver '%s' from warehouse '%s'. OnHand: %s, Available: %s, Reserved: %s, Requested: %s",
                    product.getName(), warehouse.getName(),
                    inventory.getQuantityOnHand(), inventory.getAvailableQuantity(), inventory.getReservedQuantity(), qty));
        }

        BigDecimal previousStock = inventory.getQuantityOnHand();
        inventory.setQuantityOnHand(previousStock.subtract(qty));
        inventory.setReservedQuantity(inventory.getReservedQuantity().subtract(reservedUsed));
        inventory.recalculateAvailable();
        Inventory saved = saveOrPrune(inventory);

        stockTransactionService.record(
                product, warehouse, transactionType, qty.negate(),
                previousStock, saved.getQuantityOnHand(),
                referenceType, referenceId, remarks, actor);

        return saved;
    }

    @Transactional
    public Inventory consumeReservedStock(
            Product product,
            Warehouse warehouse,
            BigDecimal quantity,
            StockTransactionType transactionType,
            StockReferenceType referenceType,
            Long referenceId,
            String remarks,
            User actor) {

        BigDecimal qty = quantity.setScale(4, RoundingMode.HALF_UP);
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Delivery quantity must be positive");
        }

        Inventory inventory = inventoryRepository
                .findByProductIdAndWarehouseIdForUpdate(product.getId(), warehouse.getId())
                .orElseThrow(() -> new InsufficientStockException(String.format(
                        "No inventory found for '%s' in warehouse '%s'", product.getName(), warehouse.getName())));

        if (inventory.getReservedQuantity().compareTo(qty) < 0 || inventory.getQuantityOnHand().compareTo(qty) < 0) {
            throw new InsufficientStockException(String.format(
                    "Insufficient reserved/on-hand stock of '%s' in warehouse '%s'. OnHand: %s, Reserved: %s, Requested: %s",
                    product.getName(), warehouse.getName(),
                    inventory.getQuantityOnHand(), inventory.getReservedQuantity(), qty));
        }

        BigDecimal previousStock = inventory.getQuantityOnHand();
        inventory.setQuantityOnHand(previousStock.subtract(qty));
        inventory.setReservedQuantity(inventory.getReservedQuantity().subtract(qty));
        inventory.recalculateAvailable();
        Inventory saved = saveOrPrune(inventory);

        stockTransactionService.record(
                product, warehouse, transactionType, qty.negate(),
                previousStock, saved.getQuantityOnHand(),
                referenceType, referenceId, remarks, actor);

        return saved;
    }

    @Transactional(readOnly = true)
    public PageResponse<StockTransactionResponse> getTransactions(
            Long productId, Long warehouseId, StockTransactionType transactionType,
            LocalDateTime fromDate, LocalDateTime toDate, String search,
            int page, int size, String sortBy, String sortDir) {
        return stockTransactionService.searchTransactions(
                productId, warehouseId, transactionType, fromDate, toDate, search, page, size, sortBy, sortDir);
    }

    /**
     * Keep inventories table strictly for items with remaining stock or active reservations.
     * Once both quantityOnHand and reservedQuantity reach zero, remove the empty row cleanly
     * (stock_transactions retains the full immutable audit trail and Low Stock Alerts still detect 0 stock).
     */
    private Inventory saveOrPrune(Inventory inventory) {
        if (inventory.getQuantityOnHand().compareTo(BigDecimal.ZERO) <= 0
                && inventory.getReservedQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            if (inventory.getId() != null) {
                inventoryRepository.delete(inventory);
                inventoryRepository.flush();
            }
            return inventory;
        }
        return inventoryRepository.save(inventory);
    }

    private Inventory getOrCreateForUpdate(Product product, Warehouse warehouse) {
        return inventoryRepository.findByProductIdAndWarehouseIdForUpdate(product.getId(), warehouse.getId())
                .orElseGet(() -> {
                    Inventory created = Inventory.builder()
                            .product(product)
                            .warehouse(warehouse)
                            .quantityOnHand(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                            .reservedQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                            .availableQuantity(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP))
                            .updatedAt(LocalDateTime.now())
                            .build();
                    return inventoryRepository.saveAndFlush(created);
                });
    }

    public InventoryResponse toResponse(Inventory inv) {
        BigDecimal unitCost = inv.getProduct().getCostPrice();
        BigDecimal stockVal = inv.getQuantityOnHand().multiply(unitCost).setScale(2, RoundingMode.HALF_UP);
        return InventoryResponse.builder()
                .id(inv.getId())
                .productId(inv.getProduct().getId())
                .productCode(inv.getProduct().getProductCode())
                .productName(inv.getProduct().getName())
                .productType(inv.getProduct().getProductType())
                .categoryName(inv.getProduct().getCategory().getName())
                .unitSymbol(inv.getProduct().getUnit().getSymbol())
                .warehouseId(inv.getWarehouse().getId())
                .warehouseCode(inv.getWarehouse().getWarehouseCode())
                .warehouseName(inv.getWarehouse().getName())
                .quantityOnHand(inv.getQuantityOnHand())
                .reservedQuantity(inv.getReservedQuantity())
                .availableQuantity(inv.getAvailableQuantity())
                .minimumStock(inv.getProduct().getMinimumStock())
                .unitCostPrice(unitCost)
                .stockValue(stockVal)
                .updatedAt(inv.getUpdatedAt())
                .build();
    }
}
