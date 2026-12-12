package com.erp.purchase.entity;

import com.erp.product.entity.Product;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "goods_receipt_items")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsReceiptItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goods_receipt_id", nullable = false)
    private GoodsReceipt goodsReceipt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_item_id", nullable = false)
    private PurchaseOrderItem purchaseOrderItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "received_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal receivedQuantity;

    @Builder.Default
    @Column(name = "accepted_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal acceptedQuantity = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "rejected_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal rejectedQuantity = BigDecimal.ZERO;

    @Builder.Default
    @Column(name = "damaged_quantity", nullable = false, precision = 15, scale = 4)
    private BigDecimal damagedQuantity = BigDecimal.ZERO;

    @Column(name = "batch_number", length = 80)
    private String batchNumber;
}
