package com.erp.bom.service;

import com.erp.bom.dto.*;
import com.erp.bom.entity.Bom;
import com.erp.bom.entity.BomItem;
import com.erp.bom.repository.BomRepository;
import com.erp.common.dto.PageResponse;
import com.erp.common.enums.BomStatus;
import com.erp.common.enums.ProductType;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.InvalidStatusTransitionException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.product.entity.Product;
import com.erp.product.service.ProductService;
import com.erp.unit.entity.Unit;
import com.erp.unit.service.UnitService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BomService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final BomRepository bomRepository;
    private final ProductService productService;
    private final UnitService unitService;

    @Transactional(readOnly = true)
    public PageResponse<BomResponse> getBoms(
            Long finishedProductId, String productFamily, BomStatus status, String search,
            int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<BomResponse> result = bomRepository.search(finishedProductId, productFamily, status, search, pageable)
                .map(bom -> toResponse(bom, false));
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public BomResponse getById(Long id) {
        return toResponse(findWithItems(id), true);
    }

    @Transactional(readOnly = true)
    public BomResponse getActiveBomForProduct(Long finishedProductId) {
        Bom bom = findActiveBomEntityForProduct(finishedProductId);
        return toResponse(bom, true);
    }

    @Transactional
    public BomResponse create(BomRequest request) {
        Product finishedProduct = validateFinishedProduct(request.getFinishedProductId());

        int version = request.getVersion() != null
                ? request.getVersion()
                : bomRepository.findMaxVersionByFinishedProductId(finishedProduct.getId()) + 1;

        if (bomRepository.existsByFinishedProductIdAndVersion(finishedProduct.getId(), version)) {
            throw new DuplicateResourceException(String.format(
                    "BOM version %d already exists for product '%s'", version, finishedProduct.getName()));
        }

        String bomCode = (request.getBomCode() != null && !request.getBomCode().isBlank())
                ? request.getBomCode().trim().toUpperCase()
                : com.erp.common.utils.DocumentNumberGenerator.generate("BOM");

        if (bomRepository.existsByBomCodeIgnoreCase(bomCode)) {
            throw new DuplicateResourceException("BOM already exists with code: " + bomCode);
        }

        Bom bom = Bom.builder()
                .finishedProduct(finishedProduct)
                .bomCode(bomCode)
                .version(version)
                .description(request.getDescription())
                .status(BomStatus.DRAFT)
                .build();

        populateAndValidateItems(bom, finishedProduct, request.getItems());

        Bom saved = bomRepository.save(bom);
        return toResponse(findWithItems(saved.getId()), true);
    }

    @Transactional
    public BomResponse update(Long id, BomRequest request) {
        Bom bom = findWithItems(id);

        if (bomRepository.countProductionOrdersUsingBom(id) > 0) {
            throw new BadRequestException("Cannot modify BOM '" + bom.getBomCode()
                    + "' because it is already referenced by one or more production orders. Create a new BOM version instead.");
        }

        if (bom.getStatus() == BomStatus.INACTIVE) {
            throw new InvalidStatusTransitionException("Cannot modify an INACTIVE historical BOM version. Create a new version instead.");
        }

        if (!bom.getFinishedProduct().getId().equals(request.getFinishedProductId())) {
            throw new BadRequestException("Cannot change the finished product of an existing BOM");
        }

        if (request.getBomCode() != null && !request.getBomCode().isBlank()) {
            String newCode = request.getBomCode().trim().toUpperCase();
            if (bomRepository.existsByBomCodeIgnoreCaseAndIdNot(newCode, id)) {
                throw new DuplicateResourceException("BOM already exists with code: " + newCode);
            }
            bom.setBomCode(newCode);
        }

        bom.setDescription(request.getDescription());
        bom.clearItems();
        bomRepository.flush();

        populateAndValidateItems(bom, bom.getFinishedProduct(), request.getItems());
        Bom saved = bomRepository.save(bom);
        return toResponse(findWithItems(saved.getId()), true);
    }

    @Transactional
    public BomResponse activate(Long id) {
        Bom bom = findWithItems(id);
        if (bom.getItems().isEmpty()) {
            throw new BadRequestException("Cannot activate a BOM with no raw material items");
        }
        if (bom.getStatus() == BomStatus.ACTIVE) {
            return toResponse(bom, true);
        }

        List<Bom> existingActive = bomRepository.findAllByFinishedProductIdAndStatus(
                bom.getFinishedProduct().getId(), BomStatus.ACTIVE);
        for (Bom activeBom : existingActive) {
            if (!activeBom.getId().equals(bom.getId())) {
                activeBom.setStatus(BomStatus.INACTIVE);
                bomRepository.save(activeBom);
            }
        }

        bom.setStatus(BomStatus.ACTIVE);
        bomRepository.save(bom);
        return toResponse(bom, true);
    }

    @Transactional
    public BomResponse deactivate(Long id) {
        Bom bom = findWithItems(id);
        bom.setStatus(BomStatus.INACTIVE);
        bomRepository.save(bom);
        return toResponse(bom, true);
    }

    @Transactional(readOnly = true)
    public BomCalculationResponse calculateRequirements(Long bomId, BigDecimal productionQuantity) {
        if (productionQuantity == null || productionQuantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Production quantity must be greater than zero");
        }
        Bom bom = findWithItems(bomId);
        return buildCalculationResponse(bom, productionQuantity);
    }

    public BomCalculationResponse buildCalculationResponse(Bom bom, BigDecimal productionQuantity) {
        BigDecimal scaledProdQty = productionQuantity.setScale(4, RoundingMode.HALF_UP);
        List<BomCalculationResponse.MaterialRequirementItem> requirements = bom.getItems().stream()
                .map(item -> {
                    BigDecimal totalQty = item.getRequiredQuantity().multiply(scaledProdQty).setScale(4, RoundingMode.HALF_UP);
                    BigDecimal zeroPct = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                    BigDecimal zeroQty = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

                    return BomCalculationResponse.MaterialRequirementItem.builder()
                            .rawMaterialId(item.getRawMaterial().getId())
                            .rawMaterialCode(item.getRawMaterial().getProductCode())
                            .rawMaterialName(item.getRawMaterial().getName())
                            .unitId(item.getUnit().getId())
                            .unitSymbol(item.getUnit().getSymbol())
                            .requiredPerUnit(item.getRequiredQuantity())
                            .wastagePercentage(zeroPct)
                            .baseRequiredQuantity(totalQty)
                            .wastageQuantity(zeroQty)
                            .totalRequiredQuantity(totalQty)
                            .build();
                })
                .toList();

        return BomCalculationResponse.builder()
                .bomId(bom.getId())
                .bomCode(bom.getBomCode())
                .bomVersion(bom.getVersion())
                .finishedProductId(bom.getFinishedProduct().getId())
                .finishedProductName(bom.getFinishedProduct().getName())
                .plannedProductionQuantity(scaledProdQty)
                .requirements(requirements)
                .build();
    }

    public BigDecimal calculateTotalMaterialRequired(BomItem item, BigDecimal productionQuantity) {
        return item.getRequiredQuantity().multiply(productionQuantity).setScale(4, RoundingMode.HALF_UP);
    }

    public Bom findWithItems(Long id) {
        return bomRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("BOM", "id", id));
    }

    public Bom findActiveBomEntityForProduct(Long finishedProductId) {
        return bomRepository.findFirstByFinishedProductIdAndStatus(finishedProductId, BomStatus.ACTIVE)
                .orElseThrow(() -> new BadRequestException(
                        "No ACTIVE Bill of Materials found for finished product ID: " + finishedProductId));
    }

    private Product validateFinishedProduct(Long finishedProductId) {
        Product product = productService.findEntity(finishedProductId);
        if (!Boolean.TRUE.equals(product.getActive())) {
            throw new BadRequestException("Finished product '" + product.getName() + "' is inactive");
        }
        if (product.getProductType() != ProductType.FINISHED_GOOD) {
            throw new BadRequestException("BOM can only be defined for FINISHED_GOOD products. Product '"
                    + product.getName() + "' is of type " + product.getProductType());
        }
        return product;
    }

    private void populateAndValidateItems(Bom bom, Product finishedProduct, List<BomItemRequest> itemRequests) {
        Set<Long> seenMaterials = new HashSet<>();
        for (BomItemRequest itemReq : itemRequests) {
            if (!seenMaterials.add(itemReq.getRawMaterialId())) {
                throw new BadRequestException("Duplicate raw material ID in BOM items: " + itemReq.getRawMaterialId());
            }
            if (itemReq.getRawMaterialId().equals(finishedProduct.getId())) {
                throw new BadRequestException("A finished product cannot be added as its own raw material");
            }

            Product rawMaterial = productService.findEntity(itemReq.getRawMaterialId());
            if (!Boolean.TRUE.equals(rawMaterial.getActive())) {
                throw new BadRequestException("Raw material '" + rawMaterial.getName() + "' is inactive");
            }
            if (rawMaterial.getProductType() != ProductType.RAW_MATERIAL) {
                throw new BadRequestException("Only RAW_MATERIAL products can be added to a BOM. '"
                        + rawMaterial.getName() + "' is of type " + rawMaterial.getProductType());
            }

            Unit unit = unitService.findEntity(itemReq.getUnitId());

            BomItem item = BomItem.builder()
                    .rawMaterial(rawMaterial)
                    .requiredQuantity(itemReq.getRequiredQuantity().setScale(4, RoundingMode.HALF_UP))
                    .unit(unit)
                    .wastagePercentage(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                    .build();
            bom.addItem(item);
        }
    }

    public BomResponse toResponse(Bom bom, boolean includeItems) {
        List<BomItemResponse> itemResponses = includeItems
                ? bom.getItems().stream().map(item -> {
                    BigDecimal requiredPerUnit = item.getRequiredQuantity().setScale(4, RoundingMode.HALF_UP);
                    return BomItemResponse.builder()
                            .id(item.getId())
                            .rawMaterialId(item.getRawMaterial().getId())
                            .rawMaterialCode(item.getRawMaterial().getProductCode())
                            .rawMaterialName(item.getRawMaterial().getName())
                            .requiredQuantity(requiredPerUnit)
                            .unitId(item.getUnit().getId())
                            .unitName(item.getUnit().getName())
                            .unitSymbol(item.getUnit().getSymbol())
                            .wastagePercentage(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                            .effectiveQuantityPerUnit(requiredPerUnit)
                            .build();
                }).toList()
                : null;

        return BomResponse.builder()
                .id(bom.getId())
                .finishedProductId(bom.getFinishedProduct().getId())
                .finishedProductCode(bom.getFinishedProduct().getProductCode())
                .finishedProductName(bom.getFinishedProduct().getName())
                .finishedProductUnitSymbol(bom.getFinishedProduct().getUnit().getSymbol())
                .bomCode(bom.getBomCode())
                .version(bom.getVersion())
                .description(bom.getDescription())
                .status(bom.getStatus())
                .items(itemResponses)
                .createdAt(bom.getCreatedAt())
                .updatedAt(bom.getUpdatedAt())
                .build();
    }
}
