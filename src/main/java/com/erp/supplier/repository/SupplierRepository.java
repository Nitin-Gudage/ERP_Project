package com.erp.supplier.repository;

import com.erp.supplier.entity.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    Optional<Supplier> findFirstByActiveTrueOrderByIdAsc();

    List<Supplier> findByActiveTrueOrderByIdAsc();

    boolean existsBySupplierCodeIgnoreCase(String supplierCode);

    boolean existsBySupplierCodeIgnoreCaseAndIdNot(String supplierCode, Long id);

    long countByActiveTrue();

    @Query("""
            SELECT s FROM Supplier s
            WHERE (:active IS NULL OR s.active = :active)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(s.supplierCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(s.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(s.contactPerson, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(s.email, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(s.phone) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Supplier> search(@Param("search") String search, @Param("active") Boolean active, Pageable pageable);
}
