package com.erp.stocktransaction.entity;

import com.erp.common.enums.StockReferenceType;
import com.erp.common.enums.StockTransactionType;
import com.erp.product.entity.Product;
import com.erp.user.entity.User;
import com.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Immutable
@Table(name = "stock_transactions")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "transaction_number", nullable = false, unique = true, updatable = false, length = 60)
    private String transactionNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false, updatable = false)
    private Warehouse warehouse;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, updatable = false, length = 30)
    private StockTransactionType transactionType;

    @Column(name = "quantity", nullable = false, updatable = false, precision = 15, scale = 4)
    private BigDecimal quantity;

    @Column(name = "previous_stock", nullable = false, updatable = false, precision = 15, scale = 4)
    private BigDecimal previousStock;

    @Column(name = "updated_stock", nullable = false, updatable = false, precision = 15, scale = 4)
    private BigDecimal updatedStock;

    @Enumerated(EnumType.STRING)
    @Column(name = "reference_type", nullable = false, updatable = false, length = 30)
    private StockReferenceType referenceType;

    @Column(name = "reference_id", updatable = false)
    private Long referenceId;

    @Column(name = "remarks", updatable = false, length = 500)
    private String remarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", updatable = false)
    private User createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }
}
