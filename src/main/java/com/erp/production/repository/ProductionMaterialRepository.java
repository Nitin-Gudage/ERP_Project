package com.erp.production.repository;

import com.erp.production.entity.ProductionMaterial;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ProductionMaterialRepository extends JpaRepository<ProductionMaterial, Long> {

    @EntityGraph(attributePaths = {"rawMaterial", "unit"})
    List<ProductionMaterial> findByProductionOrderIdOrderByIdAsc(Long productionOrderId);

    @EntityGraph(attributePaths = {"productionOrder", "productionOrder.finishedProduct", "productionOrder.warehouse", "rawMaterial", "unit"})
    @Query("""
            SELECT pm FROM ProductionMaterial pm
            WHERE (:rawMaterialId IS NULL OR pm.rawMaterial.id = :rawMaterialId)
              AND (:productionOrderId IS NULL OR pm.productionOrder.id = :productionOrderId)
              AND (:fromDate IS NULL OR pm.productionOrder.productionDate >= :fromDate)
              AND (:toDate IS NULL OR pm.productionOrder.productionDate <= :toDate)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(pm.productionOrder.productionOrderNumber) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(pm.rawMaterial.productCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(pm.rawMaterial.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<ProductionMaterial> searchConsumption(
            @Param("rawMaterialId") Long rawMaterialId,
            @Param("productionOrderId") Long productionOrderId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("search") String search,
            Pageable pageable);
}
