package com.erp.warehouse.repository;

import com.erp.warehouse.entity.Warehouse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WarehouseRepository extends JpaRepository<Warehouse, Long> {

    boolean existsByWarehouseCodeIgnoreCase(String warehouseCode);

    boolean existsByWarehouseCodeIgnoreCaseAndIdNot(String warehouseCode, Long id);

    long countByActiveTrue();

    @Query("""
            SELECT w FROM Warehouse w
            WHERE (:active IS NULL OR w.active = :active)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(w.warehouseCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(w.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(w.location) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Warehouse> search(@Param("search") String search, @Param("active") Boolean active, Pageable pageable);
}
