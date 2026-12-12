package com.erp.inventory.repository;

import com.erp.common.enums.ProductType;
import com.erp.inventory.entity.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.product.id = :productId AND i.warehouse.id = :warehouseId")
    Optional<Inventory> findByProductIdAndWarehouseIdForUpdate(
            @Param("productId") Long productId,
            @Param("warehouseId") Long warehouseId);

    Optional<Inventory> findByProductIdAndWarehouseId(Long productId, Long warehouseId);

    @EntityGraph(attributePaths = {"product", "product.unit", "product.category", "warehouse"})
    @Query("SELECT i FROM Inventory i WHERE i.product.id = :productId AND (i.quantityOnHand > 0 OR i.reservedQuantity > 0)")
    List<Inventory> findByProductId(@Param("productId") Long productId);

    @EntityGraph(attributePaths = {"product", "product.unit", "product.category", "warehouse"})
    @Query("""
            SELECT i FROM Inventory i
            WHERE (i.quantityOnHand > 0 OR i.reservedQuantity > 0)
              AND (:warehouseId IS NULL OR i.warehouse.id = :warehouseId)
              AND (:productId IS NULL OR i.product.id = :productId)
              AND (:productType IS NULL OR i.product.productType = :productType)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(i.product.productCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(i.product.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(i.warehouse.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Inventory> search(
            @Param("warehouseId") Long warehouseId,
            @Param("productId") Long productId,
            @Param("productType") ProductType productType,
            @Param("search") String search,
            Pageable pageable);

    @Query("""
            SELECT p.id, p.productCode, p.name, p.productType, u.symbol, p.minimumStock,
                   COALESCE(SUM(i.quantityOnHand), 0),
                   COALESCE(SUM(i.reservedQuantity), 0),
                   COALESCE(SUM(i.availableQuantity), 0)
            FROM Product p
            JOIN p.unit u
            LEFT JOIN Inventory i ON i.product = p
            WHERE p.active = true
              AND p.minimumStock > 0
              AND (:productType IS NULL OR p.productType = :productType)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(p.productCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')))
            GROUP BY p.id, p.productCode, p.name, p.productType, u.symbol, p.minimumStock
            HAVING COALESCE(SUM(i.availableQuantity), 0) < p.minimumStock
            """)
    List<Object[]> findLowStockAggregates(@Param("productType") ProductType productType, @Param("search") String search);

    @Query("SELECT COALESCE(SUM(i.quantityOnHand * i.product.costPrice), 0) FROM Inventory i")
    BigDecimal calculateTotalInventoryValue();

    @Query("""
            SELECT COALESCE(SUM(i.availableQuantity), 0)
            FROM Inventory i
            WHERE i.product.active = true
              AND i.product.productType = :productType
            """)
    BigDecimal sumAvailableQuantityByProductType(@Param("productType") ProductType productType);

    @Query("""
            SELECT p.id, p.productCode, p.name, p.productType, u.symbol, p.minimumStock,
                   COALESCE(SUM(i.availableQuantity), 0)
            FROM Product p
            JOIN p.unit u
            LEFT JOIN Inventory i ON i.product = p
            WHERE p.active = true
              AND p.minimumStock > 0
            GROUP BY p.id, p.productCode, p.name, p.productType, u.symbol, p.minimumStock
            """)
    List<Object[]> findAllStockThresholdItems();

    @Query("""
            SELECT w.id, w.warehouseCode, w.name, w.location,
                   COUNT(DISTINCT i.product.id),
                   COALESCE(SUM(i.quantityOnHand), 0),
                   COALESCE(SUM(i.reservedQuantity), 0),
                   COALESCE(SUM(i.availableQuantity), 0),
                   COALESCE(SUM(i.quantityOnHand * p.costPrice), 0)
            FROM Warehouse w
            LEFT JOIN Inventory i ON i.warehouse = w
            LEFT JOIN i.product p
            WHERE (:warehouseId IS NULL OR w.id = :warehouseId)
            GROUP BY w.id, w.warehouseCode, w.name, w.location
            ORDER BY w.name ASC
            """)
    List<Object[]> getWarehouseWiseSummary(@Param("warehouseId") Long warehouseId);

    @Query("""
            SELECT p.id, p.productCode, p.name, p.productType, c.name, u.symbol, p.costPrice, p.minimumStock,
                   COALESCE(SUM(i.quantityOnHand), 0),
                   COALESCE(SUM(i.reservedQuantity), 0),
                   COALESCE(SUM(i.availableQuantity), 0),
                   COALESCE(SUM(i.quantityOnHand * p.costPrice), 0)
            FROM Product p
            JOIN p.category c
            JOIN p.unit u
            LEFT JOIN Inventory i ON i.product = p
            WHERE p.active = true
              AND (:productType IS NULL OR p.productType = :productType)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(p.productCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')))
            GROUP BY p.id, p.productCode, p.name, p.productType, c.name, u.symbol, p.costPrice, p.minimumStock
            ORDER BY p.name ASC
            """)
    List<Object[]> getProductWiseStockSummary(@Param("productType") ProductType productType, @Param("search") String search);
}
