package com.erp.purchase.repository;

import com.erp.purchase.entity.GoodsReceipt;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt, Long> {

    boolean existsByIdempotencyKey(String idempotencyKey);

    @EntityGraph(attributePaths = {"warehouse", "receivedBy", "items", "items.product", "items.product.unit"})
    List<GoodsReceipt> findByPurchaseOrderIdOrderByCreatedAtDesc(Long purchaseOrderId);
}
