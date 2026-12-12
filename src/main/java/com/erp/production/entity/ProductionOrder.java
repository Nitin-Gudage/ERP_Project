package com.erp.production.entity;

import com.erp.bom.entity.Bom;
import com.erp.common.entity.BaseAuditEntity;
import com.erp.common.enums.ProductionOrderStatus;
import com.erp.product.entity.Product;
import com.erp.sales.entity.SalesOrder;
import com.erp.user.entity.User;
import com.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "production_orders")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductionOrder extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "production_order_number", nullable = false, unique = true, length = 60)
    private String productionOrderNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "finished_product_id", nullable = false)
    private Product finishedProduct;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bom_id", nullable = false)
    private Bom bom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sales_order_id")
    private SalesOrder salesOrder;

    @Column(name = "planned_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal plannedQuantity;

    @Builder.Default
    @Column(name = "produced_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal producedQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Builder.Default
    @Column(name = "rejected_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal rejectedQuantity = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    @Column(name = "production_date", nullable = false)
    private LocalDate productionDate;

    @Column(name = "expected_completion_date")
    private LocalDate expectedCompletionDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ProductionOrderStatus status;

    @Builder.Default
    @Column(name = "materials_issued", nullable = false)
    private Boolean materialsIssued = false;

    @Builder.Default
    @Column(name = "materials_reserved", nullable = false)
    private Boolean materialsReserved = false;

    @Column(name = "remarks", length = 1000)
    private String remarks;

    @Column(name = "completion_remarks", length = 1000)
    private String completionRemarks;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "production_line", length = 100)
    private String productionLine;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rejected_by")
    private User rejectedBy;

    @Column(name = "rejected_at")
    private LocalDateTime rejectedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "completion_approved_by")
    private User completionApprovedBy;

    @Column(name = "completion_approved_at")
    private LocalDateTime completionApprovedAt;

    @Column(name = "qa_status", length = 30)
    private String qaStatus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "qa_inspected_by")
    private User qaInspectedBy;

    @Column(name = "qa_inspected_at")
    private LocalDateTime qaInspectedAt;

    @Column(name = "qa_passed_quantity", precision = 15, scale = 4)
    private BigDecimal qaPassedQuantity;

    @Column(name = "qa_failed_quantity", precision = 15, scale = 4)
    private BigDecimal qaFailedQuantity;

    @Column(name = "qa_remarks", length = 500)
    private String qaRemarks;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Builder.Default
    @OneToMany(mappedBy = "productionOrder", cascade = CascadeType.PERSIST)
    private List<ProductionMaterial> materials = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "productionOrder", cascade = CascadeType.PERSIST)
    @OrderBy("changedAt ASC")
    private List<ProductionStatusHistory> statusHistory = new ArrayList<>();

    public void addMaterial(ProductionMaterial material) {
        material.setProductionOrder(this);
        this.materials.add(material);
    }

    public void addStatusHistory(ProductionStatusHistory entry) {
        entry.setProductionOrder(this);
        this.statusHistory.add(entry);
    }
}
