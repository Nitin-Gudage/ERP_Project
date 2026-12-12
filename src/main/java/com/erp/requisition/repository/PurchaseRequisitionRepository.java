package com.erp.requisition.repository;

import com.erp.common.enums.PurchaseRequisitionStatus;
import com.erp.requisition.entity.PurchaseRequisition;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PurchaseRequisitionRepository extends JpaRepository<PurchaseRequisition, Long> {

    @EntityGraph(attributePaths = {
            "productionOrder", "salesOrder", "warehouse",
            "requestedBy", "reviewedBy",
            "items", "items.rawMaterial", "items.unit", "items.suggestedSupplier"
    })
    Optional<PurchaseRequisition> findWithDetailsById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pr FROM PurchaseRequisition pr WHERE pr.id = :id")
    Optional<PurchaseRequisition> findByIdForUpdate(@Param("id") Long id);

    List<PurchaseRequisition> findByProductionOrderIdAndStatusIn(Long productionOrderId, Collection<PurchaseRequisitionStatus> statuses);

    List<PurchaseRequisition> findByProductionOrderIdOrderByIdDesc(Long productionOrderId);

    @EntityGraph(attributePaths = {
            "productionOrder", "salesOrder", "warehouse", "requestedBy", "reviewedBy"
    })
    @Query("""
            SELECT pr FROM PurchaseRequisition pr
            WHERE (:status IS NULL OR pr.status = :status)
              AND (:productionOrderId IS NULL OR pr.productionOrder.id = :productionOrderId)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(pr.prNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(pr.productionOrder.productionOrderNumber, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(pr.salesOrder.soNumber, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(pr.remarks, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<PurchaseRequisition> search(
            @Param("status") PurchaseRequisitionStatus status,
            @Param("productionOrderId") Long productionOrderId,
            @Param("search") String search,
            Pageable pageable);
}
