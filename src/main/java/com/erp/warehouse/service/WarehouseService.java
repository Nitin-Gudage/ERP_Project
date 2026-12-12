package com.erp.warehouse.service;

import com.erp.common.dto.PageResponse;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.warehouse.dto.WarehouseRequest;
import com.erp.warehouse.dto.WarehouseResponse;
import com.erp.warehouse.entity.Warehouse;
import com.erp.warehouse.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;

    @Transactional(readOnly = true)
    public PageResponse<WarehouseResponse> getWarehouses(String search, Boolean active, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<WarehouseResponse> result = warehouseRepository.search(search, active, pageable).map(this::toResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public WarehouseResponse getById(Long id) {
        return toResponse(findEntity(id));
    }

    @Transactional
    public WarehouseResponse create(WarehouseRequest request) {
        String code = request.getWarehouseCode().trim().toUpperCase();
        if (warehouseRepository.existsByWarehouseCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Warehouse already exists with code: " + code);
        }
        Warehouse warehouse = Warehouse.builder()
                .warehouseCode(code)
                .name(request.getName().trim())
                .location(request.getLocation().trim())
                .description(request.getDescription())
                .active(request.getActive() == null || request.getActive())
                .build();
        return toResponse(warehouseRepository.save(warehouse));
    }

    @Transactional
    public WarehouseResponse update(Long id, WarehouseRequest request) {
        Warehouse warehouse = findEntity(id);
        String code = request.getWarehouseCode().trim().toUpperCase();
        if (warehouseRepository.existsByWarehouseCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DuplicateResourceException("Warehouse already exists with code: " + code);
        }
        warehouse.setWarehouseCode(code);
        warehouse.setName(request.getName().trim());
        warehouse.setLocation(request.getLocation().trim());
        warehouse.setDescription(request.getDescription());
        if (request.getActive() != null) {
            warehouse.setActive(request.getActive());
        }
        return toResponse(warehouseRepository.save(warehouse));
    }

    @Transactional
    public void deactivate(Long id) {
        Warehouse warehouse = findEntity(id);
        warehouse.setActive(false);
        warehouseRepository.save(warehouse);
    }

    public Warehouse findEntity(Long id) {
        return warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse", "id", id));
    }

    public Warehouse findActiveEntity(Long id) {
        Warehouse warehouse = findEntity(id);
        if (!Boolean.TRUE.equals(warehouse.getActive())) {
            throw new BadRequestException("Warehouse '" + warehouse.getName() + "' is inactive");
        }
        return warehouse;
    }

    public WarehouseResponse toResponse(Warehouse w) {
        return WarehouseResponse.builder()
                .id(w.getId())
                .warehouseCode(w.getWarehouseCode())
                .name(w.getName())
                .location(w.getLocation())
                .description(w.getDescription())
                .active(w.getActive())
                .createdAt(w.getCreatedAt())
                .updatedAt(w.getUpdatedAt())
                .build();
    }
}
