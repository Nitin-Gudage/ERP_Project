package com.erp.invoice.repository;

import com.erp.invoice.entity.Invoice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    @EntityGraph(attributePaths = {
            "salesOrder", "salesOrder.createdBy", "salesDelivery", "customer", "warehouse", "generatedBy",
            "items", "items.product", "items.product.unit"
    })
    Optional<Invoice> findWithDetailsById(Long id);

    Optional<Invoice> findBySalesDeliveryId(Long salesDeliveryId);

    @EntityGraph(attributePaths = {
            "salesOrder", "salesDelivery", "customer", "warehouse", "generatedBy",
            "items", "items.product", "items.product.unit"
    })
    List<Invoice> findBySalesOrderIdOrderByCreatedAtDesc(Long salesOrderId);

    @EntityGraph(attributePaths = {"salesOrder", "salesOrder.createdBy", "salesDelivery", "customer", "warehouse", "generatedBy"})
    @Query("""
            SELECT inv FROM Invoice inv
            WHERE (:createdById IS NULL OR inv.salesOrder.createdBy.id = :createdById)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(inv.invoiceNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(inv.salesOrder.soNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(inv.salesDelivery.deliveryNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(inv.customer.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Invoice> search(
            @Param("createdById") Long createdById,
            @Param("search") String search,
            Pageable pageable);
}
