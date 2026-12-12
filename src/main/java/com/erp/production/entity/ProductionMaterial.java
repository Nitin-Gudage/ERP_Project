package com.erp.production.entity;

import com.erp.product.entity.Product;
import com.erp.unit.entity.Unit;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(
        name = "production_materials",
        uniqueConstraints = @UniqueConstraint(name = "uk_prod_materials_order_material", columnNames = {"production_order_id", "raw_material_id"})
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductionMaterial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "production_order_id", nullable = false)
    private ProductionOrder productionOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "raw_material_id", nullable = false)
    private Product rawMaterial;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    @Column(name = "planned_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal plannedQuantity;

    @Builder.Default
    @Column(name = "reserved_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal reservedQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "wastage_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal wastagePercentage = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "issued_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal issuedQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "actual_consumed_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal actualConsumedQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "returned_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal returnedQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
}
