package com.erp.user.repository;

import com.erp.common.enums.RoleName;
import com.erp.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsernameIgnoreCase(String username);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmployeeCodeIgnoreCase(String employeeCode);

    boolean existsByEmployeeCodeIgnoreCaseAndIdNot(String employeeCode, Long id);

    boolean existsByPersonalEmailIgnoreCase(String personalEmail);

    boolean existsByPersonalEmailIgnoreCaseAndIdNot(String personalEmail, Long id);

    boolean existsByPhone(String phone);

    boolean existsByPhoneAndIdNot(String phone, Long id);

    boolean existsByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirth(
            String firstName, String lastName, java.time.LocalDate dateOfBirth);

    boolean existsByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirthAndIdNot(
            String firstName, String lastName, java.time.LocalDate dateOfBirth, Long id);

    long countByActiveTrue();

    @Query("SELECT DISTINCT u FROM User u JOIN u.roles r WHERE u.active = true AND r.name IN :roleNames")
    List<User> findActiveUsersByRoleNames(@Param("roleNames") Collection<RoleName> roleNames);

    @Query("""
            SELECT u FROM User u
            WHERE (:active IS NULL OR u.active = :active)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(u.username) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(u.employeeCode, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(u.department, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(u.designation, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<User> searchUsers(@Param("search") String search, @Param("active") Boolean active, Pageable pageable);
}
