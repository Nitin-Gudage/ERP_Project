package com.erp.purchase.repository;

import com.erp.common.enums.PurchaseOrderStatus;
import com.erp.purchase.entity.PurchaseOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {

    @EntityGraph(attributePaths = {"supplier", "productionOrder", "purchaseRequisition", "salesOrder", "targetWarehouse", "createdBy", "approvedBy", "items", "items.product", "items.product.unit"})
    Optional<PurchaseOrder> findWithDetailsById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT po FROM PurchaseOrder po WHERE po.id = :id")
    Optional<PurchaseOrder> findByIdForUpdate(@Param("id") Long id);

    List<PurchaseOrder> findByProductionOrderIdOrderByIdDesc(Long productionOrderId);

    List<PurchaseOrder> findByPurchaseRequisitionIdOrderByIdDesc(Long purchaseRequisitionId);

    List<PurchaseOrder> findBySalesOrderIdOrderByIdDesc(Long salesOrderId);

    boolean existsByProductionOrderIdAndStatusIn(Long productionOrderId, Collection<PurchaseOrderStatus> statuses);

    long countByStatusIn(Collection<PurchaseOrderStatus> statuses);

    @EntityGraph(attributePaths = {"supplier", "productionOrder", "purchaseRequisition", "salesOrder", "targetWarehouse", "createdBy", "approvedBy"})
    @Query("""
            SELECT po FROM PurchaseOrder po
            WHERE (:supplierId IS NULL OR po.supplier.id = :supplierId)
              AND (:status IS NULL OR po.status = :status)
              AND (:fromDate IS NULL OR po.orderDate >= :fromDate)
              AND (:toDate IS NULL OR po.orderDate <= :toDate)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(po.poNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(po.supplier.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(po.remarks, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<PurchaseOrder> search(
            @Param("supplierId") Long supplierId,
            @Param("status") PurchaseOrderStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("search") String search,
            Pageable pageable);
}
