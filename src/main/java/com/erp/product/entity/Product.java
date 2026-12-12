package com.erp.product.entity;

import com.erp.category.entity.Category;
import com.erp.common.entity.BaseAuditEntity;
import com.erp.common.enums.ProductType;
import com.erp.unit.entity.Unit;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "products")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Product extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_code", nullable = false, unique = true, length = 50)
    private String productCode;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "product_family", length = 80)
    private String productFamily;

    @Column(name = "variant_name", length = 100)
    private String variantName;

    @Column(name = "brand", length = 80)
    private String brand;

    @Column(name = "specifications", length = 500)
    private String specifications;

    @Column(name = "warranty_months")
    private Integer warrantyMonths;

    @Column(name = "hsn_code", length = 20)
    private String hsnCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false)
    private Unit unit;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "selling_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal sellingPrice;

    @Column(name = "cost_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal costPrice;

    @Column(name = "minimum_stock", nullable = false, precision = 15, scale = 4)
    private BigDecimal minimumStock;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_type", nullable = false, length = 30)
    private ProductType productType;

    @Builder.Default
    @Column(name = "active", nullable = false)
    private Boolean active = true;
}
