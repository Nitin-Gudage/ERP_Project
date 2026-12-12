package com.erp.production.repository;

import com.erp.production.entity.ProductionStatusHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProductionStatusHistoryRepository extends JpaRepository<ProductionStatusHistory, Long> {

    @EntityGraph(attributePaths = {"changedBy"})
    List<ProductionStatusHistory> findByProductionOrderIdOrderByChangedAtAsc(Long productionOrderId);
}
