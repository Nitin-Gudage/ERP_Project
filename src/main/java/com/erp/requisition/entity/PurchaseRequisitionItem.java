package com.erp.requisition.entity;

import com.erp.product.entity.Product;
import com.erp.supplier.entity.Supplier;
import com.erp.unit.entity.Unit;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "purchase_requisition_items")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseRequisitionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_requisition_id", nullable = false)
    private PurchaseRequisition purchaseRequisition;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "raw_material_id", nullable = false)
    private Product rawMaterial;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    @Column(name = "required_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal requiredQuantity;

    @Builder.Default
    @Column(name = "available_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal availableQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Column(name = "shortage_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal shortageQuantity;

    @Column(name = "approved_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal approvedQuantity;

    @Builder.Default
    @Column(name = "ordered_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal orderedQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "estimated_unit_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal estimatedUnitPrice = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "estimated_line_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal estimatedLineTotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "suggested_supplier_id")
    private Supplier suggestedSupplier;
}
