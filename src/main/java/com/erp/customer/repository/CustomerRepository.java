package com.erp.customer.repository;

import com.erp.customer.entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    boolean existsByCustomerCodeIgnoreCase(String customerCode);

    boolean existsByCustomerCodeIgnoreCaseAndIdNot(String customerCode, Long id);

    long countByActiveTrue();

    @Query("""
            SELECT c FROM Customer c
            WHERE (:active IS NULL OR c.active = :active)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(c.customerCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(c.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(c.contactPerson, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(c.email, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(c.phone) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Customer> search(@Param("search") String search, @Param("active") Boolean active, Pageable pageable);
}
