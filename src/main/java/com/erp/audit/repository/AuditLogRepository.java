package com.erp.audit.repository;

import com.erp.audit.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findTop6ByOrderByPerformedAtDescIdDesc();

    List<AuditLog> findTop6ByModuleNotIgnoreCaseOrderByPerformedAtDescIdDesc(String module);

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:module IS NULL OR :module = '' OR LOWER(a.module) = LOWER(:module))
              AND (:entityType IS NULL OR :entityType = '' OR LOWER(a.entityType) = LOWER(:entityType))
              AND (:action IS NULL OR :action = '' OR LOWER(a.action) = LOWER(:action))
              AND (:fromDate IS NULL OR a.performedAt >= :fromDate)
              AND (:toDate IS NULL OR a.performedAt <= :toDate)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(COALESCE(a.documentNumber, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(a.action) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(a.details, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(a.performedByUsername, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<AuditLog> search(
            @Param("module") String module,
            @Param("entityType") String entityType,
            @Param("action") String action,
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDate") LocalDateTime toDate,
            @Param("search") String search,
            Pageable pageable);
}
