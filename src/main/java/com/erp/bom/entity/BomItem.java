package com.erp.bom.entity;

import com.erp.product.entity.Product;
import com.erp.unit.entity.Unit;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(
        name = "bom_items",
        uniqueConstraints = @UniqueConstraint(name = "uk_bom_items_bom_material", columnNames = {"bom_id", "raw_material_id"})
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BomItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bom_id", nullable = false)
    private Bom bom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "raw_material_id", nullable = false)
    private Product rawMaterial;

    @Column(name = "required_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal requiredQuantity;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    @Builder.Default
    @Column(name = "wastage_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal wastagePercentage = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
}
