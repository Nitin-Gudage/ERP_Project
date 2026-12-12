package com.erp.unit.repository;

import com.erp.unit.entity.Unit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UnitRepository extends JpaRepository<Unit, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsBySymbolIgnoreCase(String symbol);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    boolean existsBySymbolIgnoreCaseAndIdNot(String symbol, Long id);

    @Query("""
            SELECT u FROM Unit u
            WHERE (:active IS NULL OR u.active = :active)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(u.symbol) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Unit> search(@Param("search") String search, @Param("active") Boolean active, Pageable pageable);
}
