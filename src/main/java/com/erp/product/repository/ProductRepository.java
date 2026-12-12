package com.erp.product.repository;

import com.erp.common.enums.ProductType;
import com.erp.product.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsByProductCodeIgnoreCase(String productCode);

    boolean existsByProductCodeIgnoreCaseAndIdNot(String productCode, Long id);

    long countByActiveTrue();

    long countByProductTypeAndActiveTrue(ProductType productType);

    @Query("""
            SELECT DISTINCT p.productFamily FROM Product p
            WHERE p.active = true AND p.productFamily IS NOT NULL AND p.productFamily <> ''
              AND (:productType IS NULL OR p.productType = :productType)
            ORDER BY p.productFamily ASC
            """)
    List<String> findDistinctProductFamilies(@Param("productType") ProductType productType);

    @EntityGraph(attributePaths = {"category", "unit"})
    @Query("""
            SELECT p FROM Product p
            WHERE (:active IS NULL OR p.active = :active)
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:productType IS NULL OR p.productType = :productType)
              AND (:productFamily IS NULL OR :productFamily = '' OR LOWER(p.productFamily) = LOWER(:productFamily))
              AND (:search IS NULL OR :search = '' OR
                   LOWER(p.productCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(p.productFamily, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(p.variantName, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(p.brand, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(p.hsnCode, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(p.specifications, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(p.description, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Product> search(
            @Param("search") String search,
            @Param("categoryId") Long categoryId,
            @Param("productType") ProductType productType,
            @Param("productFamily") String productFamily,
            @Param("active") Boolean active,
            Pageable pageable);
}
