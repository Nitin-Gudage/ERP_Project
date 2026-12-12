package com.erp.audit.repository;

import com.erp.audit.entity.ApprovalHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ApprovalHistoryRepository extends JpaRepository<ApprovalHistory, Long> {

    @EntityGraph(attributePaths = {"actedBy"})
    List<ApprovalHistory> findByEntityTypeAndEntityIdOrderByActedAtDesc(String entityType, Long entityId);

    @EntityGraph(attributePaths = {"actedBy"})
    @Query("""
            SELECT a FROM ApprovalHistory a
            WHERE (:entityType IS NULL OR :entityType = '' OR a.entityType = :entityType)
              AND (:fromDate IS NULL OR a.actedAt >= :fromDate)
              AND (:toDate IS NULL OR a.actedAt <= :toDate)
              AND (:search IS NULL OR :search = '' OR
                   LOWER(COALESCE(a.documentNumber, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(a.action) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(COALESCE(a.remarks, '')) LIKE LOWER(CONCAT('%', :search, '%')) OR
                   LOWER(a.actedBy.username) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<ApprovalHistory> search(
            @Param("entityType") String entityType,
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDate") LocalDateTime toDate,
            @Param("search") String search,
            Pageable pageable);
}
