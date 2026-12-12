package com.erp.product.service;

import com.erp.category.entity.Category;
import com.erp.category.service.CategoryService;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.ProductType;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.product.dto.ProductRequest;
import com.erp.product.dto.ProductResponse;
import com.erp.product.entity.Product;
import com.erp.product.repository.ProductRepository;
import com.erp.security.SecurityUtils;
import com.erp.unit.entity.Unit;
import com.erp.unit.service.UnitService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryService categoryService;
    private final UnitService unitService;
    private final SecurityUtils securityUtils;

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> getProducts(
            String search, Long categoryId, ProductType productType, String productFamily, Boolean active,
            int page, int size, String sortBy, String sortDir) {
        ProductType effectiveType = productType;
        if (securityUtils.isSalesOnly()) {
            if (productType == ProductType.RAW_MATERIAL) {
                throw new AccessDeniedException("Sales users do not have access to raw materials");
            }
            effectiveType = ProductType.FINISHED_GOOD;
        }
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<ProductResponse> result = productRepository
                .search(search, categoryId, effectiveType, productFamily, active, pageable)
                .map(this::toResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public List<String> getProductFamilies(ProductType productType) {
        ProductType effectiveType = securityUtils.isSalesOnly() ? ProductType.FINISHED_GOOD : productType;
        return productRepository.findDistinctProductFamilies(effectiveType);
    }

    @Transactional(readOnly = true)
    public ProductResponse getById(Long id) {
        Product product = findEntity(id);
        if (securityUtils.isSalesOnly() && product.getProductType() == ProductType.RAW_MATERIAL) {
            throw new AccessDeniedException("Sales users do not have access to raw materials");
        }
        return toResponse(product);
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        String code = request.getProductCode().trim().toUpperCase();
        if (productRepository.existsByProductCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Product already exists with code: " + code);
        }

        Category category = categoryService.findEntity(request.getCategoryId());
        if (!Boolean.TRUE.equals(category.getActive())) {
            throw new BadRequestException("Cannot assign an inactive category to a product");
        }

        Unit unit = unitService.findEntity(request.getUnitId());
        if (!Boolean.TRUE.equals(unit.getActive())) {
            throw new BadRequestException("Cannot assign an inactive unit to a product");
        }

        Product product = Product.builder()
                .productCode(code)
                .name(request.getName().trim())
                .productFamily(trimOrNull(request.getProductFamily()))
                .variantName(trimOrNull(request.getVariantName()))
                .brand(trimOrNull(request.getBrand()))
                .specifications(trimOrNull(request.getSpecifications()))
                .warrantyMonths(request.getWarrantyMonths())
                .hsnCode(trimOrNull(request.getHsnCode()))
                .category(category)
                .unit(unit)
                .description(request.getDescription())
                .sellingPrice(request.getSellingPrice().setScale(2, RoundingMode.HALF_UP))
                .costPrice(request.getCostPrice().setScale(2, RoundingMode.HALF_UP))
                .minimumStock(request.getMinimumStock().setScale(4, RoundingMode.HALF_UP))
                .productType(request.getProductType())
                .active(request.getActive() == null || request.getActive())
                .build();

        return toResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = findEntity(id);
        String code = request.getProductCode().trim().toUpperCase();
        if (productRepository.existsByProductCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DuplicateResourceException("Product already exists with code: " + code);
        }

        Category category = categoryService.findEntity(request.getCategoryId());
        Unit unit = unitService.findEntity(request.getUnitId());

        product.setProductCode(code);
        product.setName(request.getName().trim());
        product.setProductFamily(trimOrNull(request.getProductFamily()));
        product.setVariantName(trimOrNull(request.getVariantName()));
        product.setBrand(trimOrNull(request.getBrand()));
        product.setSpecifications(trimOrNull(request.getSpecifications()));
        product.setWarrantyMonths(request.getWarrantyMonths());
        product.setHsnCode(trimOrNull(request.getHsnCode()));
        product.setCategory(category);
        product.setUnit(unit);
        product.setDescription(request.getDescription());
        product.setSellingPrice(request.getSellingPrice().setScale(2, RoundingMode.HALF_UP));
        product.setCostPrice(request.getCostPrice().setScale(2, RoundingMode.HALF_UP));
        product.setMinimumStock(request.getMinimumStock().setScale(4, RoundingMode.HALF_UP));
        product.setProductType(request.getProductType());
        if (request.getActive() != null) {
            product.setActive(request.getActive());
        }

        return toResponse(productRepository.save(product));
    }

    @Transactional
    public void deactivate(Long id) {
        Product product = findEntity(id);
        product.setActive(false);
        productRepository.save(product);
    }

    public Product findEntity(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
    }

    private String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    public ProductResponse toResponse(Product p) {
        return ProductResponse.builder()
                .id(p.getId())
                .productCode(p.getProductCode())
                .name(p.getName())
                .productFamily(p.getProductFamily())
                .variantName(p.getVariantName())
                .brand(p.getBrand())
                .specifications(p.getSpecifications())
                .warrantyMonths(p.getWarrantyMonths())
                .hsnCode(p.getHsnCode())
                .categoryId(p.getCategory().getId())
                .categoryName(p.getCategory().getName())
                .unitId(p.getUnit().getId())
                .unitName(p.getUnit().getName())
                .unitSymbol(p.getUnit().getSymbol())
                .description(p.getDescription())
                .sellingPrice(p.getSellingPrice())
                .costPrice(p.getCostPrice())
                .minimumStock(p.getMinimumStock())
                .productType(p.getProductType())
                .active(p.getActive())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}
