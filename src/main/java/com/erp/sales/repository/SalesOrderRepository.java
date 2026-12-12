package com.erp.sales.repository;

import com.erp.common.enums.SalesOrderStatus;
import com.erp.sales.entity.SalesOrder;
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

public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {

    @EntityGraph(attributePaths = {
            "customer", "warehouse", "createdBy", "confirmedBy",
            "approvedBy", "rejectedBy", "dispatchApprovedBy",
            "deleteRequestedBy", "deleteReviewedBy",
            "editRequestedBy", "editReviewedBy",
            "items", "items.product", "items.product.unit"
    })
    Optional<SalesOrder> findWithDetailsById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT so FROM SalesOrder so WHERE so.id = :id")
    Optional<SalesOrder> findByIdForUpdate(@Param("id") Long id);

    long countByStatusIn(Collection<SalesOrderStatus> statuses);

    long countByCreatedById(Long createdById);

    long countByCreatedByIdAndStatus(Long createdById, SalesOrderStatus status);

    @Query("""
            SELECT COUNT(so) FROM SalesOrder so
            WHERE so.deleted = false
              AND so.status NOT IN :excludedStatuses
            """)
    long countActiveOrders(@Param("excludedStatuses") Collection<SalesOrderStatus> excludedStatuses);

    @Query("""
            SELECT COUNT(so) FROM SalesOrder so
            WHERE so.deleted = false
              AND so.status NOT IN :excludedStatuses
              AND so.orderDate >= :fromDate
              AND so.orderDate <= :toDate
            """)
    long countActiveOrdersBetween(
            @Param("excludedStatuses") Collection<SalesOrderStatus> excludedStatuses,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT COALESCE(SUM(so.grandTotal), 0) FROM SalesOrder so
            WHERE so.deleted = false
              AND so.status NOT IN :excludedStatuses
            """)
    BigDecimal sumActiveRevenue(@Param("excludedStatuses") Collection<SalesOrderStatus> excludedStatuses);

    @Query("""
            SELECT COALESCE(SUM(so.grandTotal), 0) FROM SalesOrder so
            WHERE so.deleted = false
              AND so.status NOT IN :excludedStatuses
              AND so.orderDate >= :fromDate
              AND so.orderDate <= :toDate
            """)
    BigDecimal sumActiveRevenueBetween(
            @Param("excludedStatuses") Collection<SalesOrderStatus> excludedStatuses,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT YEAR(so.orderDate), MONTH(so.orderDate), COALESCE(SUM(item.orderedQuantity), 0)
            FROM SalesOrder so
            JOIN so.items item
            WHERE so.deleted = false
              AND so.status NOT IN :excludedStatuses
              AND so.orderDate >= :fromDate
            GROUP BY YEAR(so.orderDate), MONTH(so.orderDate)
            """)
    List<Object[]> findMonthlySalesQuantities(
            @Param("excludedStatuses") Collection<SalesOrderStatus> excludedStatuses,
            @Param("fromDate") LocalDate fromDate);

    @Query("""
            SELECT so.status, COUNT(so)
            FROM SalesOrder so
            WHERE so.deleted = false
              AND so.status NOT IN :excludedStatuses
            GROUP BY so.status
            """)
    List<Object[]> countByStatusGrouped(@Param("excludedStatuses") Collection<SalesOrderStatus> excludedStatuses);

    @Query("""
            SELECT so.id FROM SalesOrder so
            WHERE so.deleted = false
              AND so.status <> com.erp.common.enums.SalesOrderStatus.DELETED
            ORDER BY so.orderDate DESC, so.id DESC
            """)
    List<Long> findRecentOrderIds(Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "items", "items.product"})
    @Query("SELECT so FROM SalesOrder so WHERE so.id IN :ids")
    List<SalesOrder> findWithCustomerAndItemsByIdIn(@Param("ids") Collection<Long> ids);

    @EntityGraph(attributePaths = {
            "customer", "warehouse", "createdBy", "confirmedBy",
            "approvedBy", "rejectedBy", "dispatchApprovedBy",
            "deleteRequestedBy", "deleteReviewedBy",
            "editRequestedBy", "editReviewedBy"
    })
    @Query("""
            SELECT so FROM SalesOrder so
            WHERE (:customerId IS NULL OR so.customer.id = :customerId)
              AND (:createdById IS NULL OR so.createdBy.id = :createdById)
              AND (:status IS NULL OR so.status = :status)
              AND (:fromDate IS NULL OR so.orderDate >= :fromDate)
              AND (:toDate IS NULL OR so.orderDate <= :toDate)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(so.soNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(so.customer.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(so.createdBy.username) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(so.remarks, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<SalesOrder> search(
            @Param("customerId") Long customerId,
            @Param("createdById") Long createdById,
            @Param("status") SalesOrderStatus status,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("search") String search,
            Pageable pageable);
}
