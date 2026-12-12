package com.erp.sales.repository;

import com.erp.common.enums.DispatchStatus;
import com.erp.sales.entity.SalesDelivery;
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

public interface SalesDeliveryRepository extends JpaRepository<SalesDelivery, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    boolean existsBySalesOrderIdAndStatusIn(Long salesOrderId, Collection<DispatchStatus> statuses);

    Optional<SalesDelivery> findFirstBySalesOrderIdAndStatusInOrderByIdAsc(
            Long salesOrderId, Collection<DispatchStatus> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sd FROM SalesDelivery sd WHERE sd.id = :id")
    Optional<SalesDelivery> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {
            "salesOrder", "salesOrder.customer", "warehouse",
            "deliveredBy", "authorizedBy", "packedBy",
            "items", "items.salesOrderItem", "items.product", "items.product.unit"
    })
    Optional<SalesDelivery> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {
            "salesOrder", "salesOrder.customer", "warehouse",
            "deliveredBy", "authorizedBy", "packedBy",
            "items", "items.product", "items.product.unit"
    })
    List<SalesDelivery> findBySalesOrderIdOrderByCreatedAtDesc(Long salesOrderId);

    @EntityGraph(attributePaths = {
            "salesOrder", "salesOrder.customer", "warehouse",
            "deliveredBy", "authorizedBy", "packedBy"
    })
    @Query("""
            SELECT sd FROM SalesDelivery sd
            WHERE (:status IS NULL OR sd.status = :status)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(sd.deliveryNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(sd.salesOrder.soNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(sd.salesOrder.customer.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<SalesDelivery> search(
            @Param("status") DispatchStatus status,
            @Param("search") String search,
            Pageable pageable);
}
