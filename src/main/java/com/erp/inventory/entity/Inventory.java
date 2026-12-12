package com.erp.inventory.entity;

import com.erp.product.entity.Product;
import com.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "inventories",
        uniqueConstraints = @UniqueConstraint(name = "uk_inventory_product_warehouse", columnNames = {"product_id", "warehouse_id"})
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Builder.Default
    @Column(name = "quantity_on_hand", nullable = false, precision = 15, scale = 4)
    private BigDecimal quantityOnHand = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "reserved_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal reservedQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "available_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal availableQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public void recalculateAvailable() {
        this.quantityOnHand = this.quantityOnHand.setScale(4, RoundingMode.HALF_UP);
        this.reservedQuantity = this.reservedQuantity.setScale(4, RoundingMode.HALF_UP);
        this.availableQuantity = this.quantityOnHand.subtract(this.reservedQuantity).setScale(4, RoundingMode.HALF_UP);
        this.updatedAt = LocalDateTime.now();
    }

    @PrePersist
    @PreUpdate
    protected void syncState() {
        recalculateAvailable();
    }
}
