package com.erp.bom.entity;

import com.erp.common.entity.BaseAuditEntity;
import com.erp.common.enums.BomStatus;
import com.erp.product.entity.Product;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "boms",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_boms_code", columnNames = "bom_code"),
                @UniqueConstraint(name = "uk_boms_product_version", columnNames = {"finished_product_id", "version"})
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Bom extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "finished_product_id", nullable = false)
    private Product finishedProduct;

    @Column(name = "bom_code", nullable = false, unique = true, length = 60)
    private String bomCode;

    @Column(name = "version", nullable = false)
    private Integer version;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BomStatus status;

    @Builder.Default
    @OneToMany(mappedBy = "bom", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BomItem> items = new ArrayList<>();

    public void addItem(BomItem item) {
        item.setBom(this);
        this.items.add(item);
    }

    public void clearItems() {
        this.items.forEach(item -> item.setBom(null));
        this.items.clear();
    }
}
