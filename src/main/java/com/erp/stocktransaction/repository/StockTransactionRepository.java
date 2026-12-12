package com.erp.stocktransaction.repository;

import com.erp.common.enums.ProductType;
import com.erp.common.enums.StockTransactionType;
import com.erp.stocktransaction.entity.StockTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface StockTransactionRepository extends JpaRepository<StockTransaction, Long> {

    @Query("""
            SELECT COALESCE(SUM(st.updatedStock - st.previousStock), 0)
            FROM StockTransaction st
            WHERE st.product.productType = :productType
              AND st.createdAt >= :since
            """)
    BigDecimal sumNetStockChangeSince(
            @Param("productType") ProductType productType,
            @Param("since") LocalDateTime since);

    @EntityGraph(attributePaths = {"product", "product.unit", "warehouse", "createdBy"})
    List<StockTransaction> findTop6ByOrderByCreatedAtDescIdDesc();

    @EntityGraph(attributePaths = {"product", "product.unit", "warehouse", "createdBy"})
    @Query("""
            SELECT st FROM StockTransaction st
            WHERE (:productId IS NULL OR st.product.id = :productId)
              AND (:warehouseId IS NULL OR st.warehouse.id = :warehouseId)
              AND (:transactionType IS NULL OR st.transactionType = :transactionType)
              AND (:fromDate IS NULL OR st.createdAt >= :fromDate)
              AND (:toDate IS NULL OR st.createdAt <= :toDate)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(st.transactionNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(st.product.productCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(st.product.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(st.warehouse.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(st.remarks, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<StockTransaction> search(
            @Param("productId") Long productId,
            @Param("warehouseId") Long warehouseId,
            @Param("transactionType") StockTransactionType transactionType,
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDate") LocalDateTime toDate,
            @Param("search") String search,
            Pageable pageable);
}
