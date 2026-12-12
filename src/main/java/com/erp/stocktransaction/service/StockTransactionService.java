package com.erp.stocktransaction.service;

import com.erp.common.dto.PageResponse;
import com.erp.common.enums.StockReferenceType;
import com.erp.common.enums.StockTransactionType;
import com.erp.common.utils.DocumentNumberGenerator;
import com.erp.common.utils.PaginationUtils;
import com.erp.product.entity.Product;
import com.erp.stocktransaction.dto.StockTransactionResponse;
import com.erp.stocktransaction.entity.StockTransaction;
import com.erp.stocktransaction.repository.StockTransactionRepository;
import com.erp.user.entity.User;
import com.erp.warehouse.entity.Warehouse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class StockTransactionService {

    private final StockTransactionRepository stockTransactionRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public StockTransaction record(
            Product product,
            Warehouse warehouse,
            StockTransactionType transactionType,
            BigDecimal quantity,
            BigDecimal previousStock,
            BigDecimal updatedStock,
            StockReferenceType referenceType,
            Long referenceId,
            String remarks,
            User actor) {

        StockTransaction tx = StockTransaction.builder()
                .transactionNumber(DocumentNumberGenerator.generate("TXN"))
                .product(product)
                .warehouse(warehouse)
                .transactionType(transactionType)
                .quantity(quantity.setScale(4, RoundingMode.HALF_UP))
                .previousStock(previousStock.setScale(4, RoundingMode.HALF_UP))
                .updatedStock(updatedStock.setScale(4, RoundingMode.HALF_UP))
                .referenceType(referenceType)
                .referenceId(referenceId)
                .remarks(remarks)
                .createdBy(actor)
                .createdAt(LocalDateTime.now())
                .build();
        return stockTransactionRepository.save(tx);
    }

    @Transactional(readOnly = true)
    public PageResponse<StockTransactionResponse> searchTransactions(
            Long productId,
            Long warehouseId,
            StockTransactionType transactionType,
            LocalDateTime fromDate,
            LocalDateTime toDate,
            String search,
            int page,
            int size,
            String sortBy,
            String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<StockTransactionResponse> result = stockTransactionRepository
                .search(productId, warehouseId, transactionType, fromDate, toDate, search, pageable)
                .map(this::toResponse);
        return PageResponse.from(result);
    }

    public StockTransactionResponse toResponse(StockTransaction tx) {
        return StockTransactionResponse.builder()
                .id(tx.getId())
                .transactionNumber(tx.getTransactionNumber())
                .productId(tx.getProduct().getId())
                .productCode(tx.getProduct().getProductCode())
                .productName(tx.getProduct().getName())
                .unitSymbol(tx.getProduct().getUnit().getSymbol())
                .warehouseId(tx.getWarehouse().getId())
                .warehouseCode(tx.getWarehouse().getWarehouseCode())
                .warehouseName(tx.getWarehouse().getName())
                .transactionType(tx.getTransactionType())
                .quantity(tx.getQuantity())
                .previousStock(tx.getPreviousStock())
                .updatedStock(tx.getUpdatedStock())
                .referenceType(tx.getReferenceType())
                .referenceId(tx.getReferenceId())
                .remarks(tx.getRemarks())
                .createdByUsername(tx.getCreatedBy() != null ? tx.getCreatedBy().getUsername() : null)
                .createdAt(tx.getCreatedAt())
                .build();
    }
}
