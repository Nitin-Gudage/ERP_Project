package com.erp.employee.repository;

import com.erp.employee.entity.Employee;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {

    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);

    boolean existsByEmployeeCodeIgnoreCaseAndIdNot(String employeeCode, Long id);

    long countByActiveTrue();

    @Query("""
            SELECT e FROM Employee e
            WHERE (:active IS NULL OR e.active = :active)
              AND (:department IS NULL OR :department = '' OR LOWER(e.department) = LOWER(:department))
              AND (:search IS NULL OR :search = '' OR
                   LOWER(e.employeeCode) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(e.name) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(e.department) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(e.designation) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(e.email, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Employee> search(
            @Param("search") String search,
            @Param("department") String department,
            @Param("active") Boolean active,
            Pageable pageable);
}
