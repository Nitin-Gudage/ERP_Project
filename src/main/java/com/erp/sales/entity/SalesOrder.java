package com.erp.sales.entity;

import com.erp.common.entity.BaseAuditEntity;
import com.erp.common.enums.DeleteRequestStatus;
import com.erp.common.enums.SalesOrderStatus;
import com.erp.customer.entity.Customer;
import com.erp.user.entity.User;
import com.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "sales_orders")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalesOrder extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "so_number", nullable = false, unique = true, length = 60)
    private String soNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private Warehouse warehouse;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "expected_delivery_date")
    private LocalDate expectedDeliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SalesOrderStatus status;

    @Column(name = "subtotal", nullable = false, precision = 15, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "tax_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal taxAmount;

    @Column(name = "grand_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal grandTotal;

    @Column(name = "remarks", length = 1000)
    private String remarks;

    @Builder.Default
    @Column(name = "deleted", nullable = false)
    private Boolean deleted = false;

    @Builder.Default
    @Column(name = "delete_requested", nullable = false)
    private Boolean deleteRequested = false;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "delete_request_status", nullable = false, length = 20)
    private DeleteRequestStatus deleteRequestStatus = DeleteRequestStatus.NONE;

    @Column(name = "delete_reason", length = 500)
    private String deleteReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "delete_requested_by")
    private User deleteRequestedBy;

    @Column(name = "delete_requested_at")
    private LocalDateTime deleteRequestedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "delete_reviewed_by")
    private User deleteReviewedBy;

    @Column(name = "delete_reviewed_at")
    private LocalDateTime deleteReviewedAt;

    @Builder.Default
    @Column(name = "edit_requested", nullable = false)
    private Boolean editRequested = false;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "edit_request_status", nullable = false, length = 20)
    private DeleteRequestStatus editRequestStatus = DeleteRequestStatus.NONE;

    @Column(name = "edit_reason", length = 500)
    private String editReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "edit_requested_by")
    private User editRequestedBy;

    @Column(name = "edit_requested_at")
    private LocalDateTime editRequestedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "edit_reviewed_by")
    private User editReviewedBy;

    @Column(name = "edit_reviewed_at")
    private LocalDateTime editReviewedAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "confirmed_by")
    private User confirmedBy;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by")
    private User approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rejected_by")
    private User rejectedBy;

    @Column(name = "rejected_at")
    private LocalDateTime rejectedAt;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Builder.Default
    @Column(name = "dispatch_approved", nullable = false)
    private Boolean dispatchApproved = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatch_approved_by")
    private User dispatchApprovedBy;

    @Column(name = "dispatch_approved_at")
    private LocalDateTime dispatchApprovedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Builder.Default
    @OneToMany(mappedBy = "salesOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SalesOrderItem> items = new ArrayList<>();

    public void addItem(SalesOrderItem item) {
        item.setSalesOrder(this);
        this.items.add(item);
    }

    public void clearItems() {
        this.items.forEach(item -> item.setSalesOrder(null));
        this.items.clear();
    }
}
