package com.erp.production.repository;

import com.erp.common.enums.ProductionOrderStatus;
import com.erp.production.entity.ProductionOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductionOrderRepository extends JpaRepository<ProductionOrder, Long> {

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit", "bom", "warehouse", "salesOrder", "createdBy", "approvedBy", "rejectedBy", "completionApprovedBy", "qaInspectedBy"})
    Optional<ProductionOrder> findWithHeaderById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT po FROM ProductionOrder po WHERE po.id = :id")
    Optional<ProductionOrder> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit", "warehouse"})
    List<ProductionOrder> findBySalesOrderIdOrderByIdAsc(Long salesOrderId);

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit", "warehouse"})
    List<ProductionOrder> findBySalesOrderIdOrderByIdDesc(Long salesOrderId);

    @EntityGraph(attributePaths = {"finishedProduct", "warehouse", "salesOrder", "salesOrder.approvedBy"})
    List<ProductionOrder> findByWarehouseIdAndStatusIn(Long warehouseId, Collection<ProductionOrderStatus> statuses);

    long countByStatusIn(Collection<ProductionOrderStatus> statuses);

    long countByStatus(ProductionOrderStatus status);

    @Query("""
            SELECT COALESCE(SUM(
                CASE WHEN po.qaPassedQuantity IS NOT NULL AND po.qaPassedQuantity > 0 THEN po.qaPassedQuantity
                     ELSE po.producedQuantity END
            ), 0)
            FROM ProductionOrder po
            WHERE po.status NOT IN :excludedStatuses
            """)
    BigDecimal sumTotalProducedUnits(@Param("excludedStatuses") Collection<ProductionOrderStatus> excludedStatuses);

    @Query("""
            SELECT COALESCE(SUM(
                CASE WHEN po.qaPassedQuantity IS NOT NULL AND po.qaPassedQuantity > 0 THEN po.qaPassedQuantity
                     ELSE po.producedQuantity END
            ), 0)
            FROM ProductionOrder po
            WHERE po.status NOT IN :excludedStatuses
              AND po.productionDate >= :fromDate
              AND po.productionDate <= :toDate
            """)
    BigDecimal sumProducedUnitsBetween(
            @Param("excludedStatuses") Collection<ProductionOrderStatus> excludedStatuses,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT YEAR(po.productionDate), MONTH(po.productionDate),
                   COALESCE(SUM(
                       CASE WHEN po.qaPassedQuantity IS NOT NULL AND po.qaPassedQuantity > 0 THEN po.qaPassedQuantity
                            WHEN po.producedQuantity > 0 THEN po.producedQuantity
                            ELSE po.plannedQuantity END
                   ), 0)
            FROM ProductionOrder po
            WHERE po.status NOT IN :excludedStatuses
              AND po.productionDate >= :fromDate
            GROUP BY YEAR(po.productionDate), MONTH(po.productionDate)
            """)
    List<Object[]> findMonthlyProductionTotals(
            @Param("excludedStatuses") Collection<ProductionOrderStatus> excludedStatuses,
            @Param("fromDate") LocalDate fromDate);

    @Query("""
            SELECT p.id, p.name,
                   COALESCE(SUM(
                       CASE WHEN po.qaPassedQuantity IS NOT NULL AND po.qaPassedQuantity > 0 THEN po.qaPassedQuantity
                            ELSE po.producedQuantity END
                   ), 0),
                   COALESCE(SUM(po.plannedQuantity), 0)
            FROM ProductionOrder po
            JOIN po.finishedProduct p
            WHERE po.status NOT IN :excludedStatuses
            GROUP BY p.id, p.name
            """)
    List<Object[]> findProductWiseProductionTotals(
            @Param("excludedStatuses") Collection<ProductionOrderStatus> excludedStatuses);

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit", "warehouse"})
    @Query("""
            SELECT po FROM ProductionOrder po
            WHERE po.status NOT IN :excludedStatuses
              AND po.productionDate >= :fromDate
              AND po.productionDate <= :toDate
            ORDER BY po.productionDate DESC, po.id DESC
            """)
    List<ProductionOrder> findScheduleBetween(
            @Param("excludedStatuses") Collection<ProductionOrderStatus> excludedStatuses,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            Pageable pageable);

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit", "warehouse"})
    @Query("""
            SELECT po FROM ProductionOrder po
            WHERE po.status NOT IN :excludedStatuses
            ORDER BY po.productionDate DESC, po.id DESC
            """)
    List<ProductionOrder> findRecentActive(
            @Param("excludedStatuses") Collection<ProductionOrderStatus> excludedStatuses,
            Pageable pageable);

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit", "bom", "warehouse", "salesOrder", "createdBy", "approvedBy", "rejectedBy", "completionApprovedBy", "qaInspectedBy"})
    @Query("""
            SELECT po FROM ProductionOrder po
            WHERE (:finishedProductId IS NULL OR po.finishedProduct.id = :finishedProductId)
              AND (:warehouseId IS NULL OR po.warehouse.id = :warehouseId)
              AND (:status IS NULL OR po.status = :status)
              AND (:fromDate IS NULL OR po.productionDate >= :fromDate)
              AND (:toDate IS NULL OR po.productionDate <= :toDate)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(po.productionOrderNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(po.finishedProduct.productCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(po.finishedProduct.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(po.remarks, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<ProductionOrder> search(
            @Param("finishedProductId") Long finishedProductId,
            @Param("warehouseId") Long warehouseId,
            @Param("status") ProductionOrderStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("search") String search,
            Pageable pageable);
}
