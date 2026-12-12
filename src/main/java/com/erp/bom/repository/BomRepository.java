package com.erp.bom.repository;

import com.erp.bom.entity.Bom;
import com.erp.common.enums.BomStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BomRepository extends JpaRepository<Bom, Long> {

    boolean existsByBomCodeIgnoreCase(String bomCode);

    boolean existsByBomCodeIgnoreCaseAndIdNot(String bomCode, Long id);

    boolean existsByFinishedProductIdAndVersion(Long finishedProductId, Integer version);

    @Query("SELECT COALESCE(MAX(b.version), 0) FROM Bom b WHERE b.finishedProduct.id = :finishedProductId")
    Integer findMaxVersionByFinishedProductId(@Param("finishedProductId") Long finishedProductId);

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit", "items", "items.rawMaterial", "items.unit"})
    Optional<Bom> findWithItemsById(Long id);

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit", "items", "items.rawMaterial", "items.unit"})
    Optional<Bom> findFirstByFinishedProductIdAndStatus(Long finishedProductId, BomStatus status);

    List<Bom> findAllByFinishedProductIdAndStatus(Long finishedProductId, BomStatus status);

    @Query(value = "SELECT COUNT(*) FROM production_orders WHERE bom_id = :bomId", nativeQuery = true)
    long countProductionOrdersUsingBom(@Param("bomId") Long bomId);

    @EntityGraph(attributePaths = {"finishedProduct", "finishedProduct.unit"})
    @Query("""
            SELECT b FROM Bom b
            WHERE (:finishedProductId IS NULL OR b.finishedProduct.id = :finishedProductId)
              AND (:productFamily IS NULL OR :productFamily = '' OR LOWER(COALESCE(b.finishedProduct.productFamily, '')) = LOWER(:productFamily))
              AND (:status IS NULL OR b.status = :status)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(b.bomCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(b.finishedProduct.productCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(b.finishedProduct.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Bom> search(
            @Param("finishedProductId") Long finishedProductId,
            @Param("productFamily") String productFamily,
            @Param("status") BomStatus status,
            @Param("search") String search,
            Pageable pageable);
}
