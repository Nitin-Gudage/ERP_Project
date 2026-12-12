package com.erp.unit.service;

import com.erp.common.dto.PageResponse;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.unit.dto.UnitRequest;
import com.erp.unit.dto.UnitResponse;
import com.erp.unit.entity.Unit;
import com.erp.unit.repository.UnitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UnitService {

    private final UnitRepository unitRepository;

    @Transactional(readOnly = true)
    public PageResponse<UnitResponse> getUnits(String search, Boolean active, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<UnitResponse> result = unitRepository.search(search, active, pageable).map(this::toResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public UnitResponse getById(Long id) {
        return toResponse(findEntity(id));
    }

    @Transactional
    public UnitResponse create(UnitRequest request) {
        String name = request.getName().trim();
        String symbol = request.getSymbol().trim();
        if (unitRepository.existsByNameIgnoreCase(name)) {
            throw new DuplicateResourceException("Unit already exists with name: " + name);
        }
        if (unitRepository.existsBySymbolIgnoreCase(symbol)) {
            throw new DuplicateResourceException("Unit already exists with symbol: " + symbol);
        }
        Unit unit = Unit.builder()
                .name(name)
                .symbol(symbol)
                .description(request.getDescription())
                .active(request.getActive() == null || request.getActive())
                .build();
        return toResponse(unitRepository.save(unit));
    }

    @Transactional
    public UnitResponse update(Long id, UnitRequest request) {
        Unit unit = findEntity(id);
        String name = request.getName().trim();
        String symbol = request.getSymbol().trim();
        if (unitRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new DuplicateResourceException("Unit already exists with name: " + name);
        }
        if (unitRepository.existsBySymbolIgnoreCaseAndIdNot(symbol, id)) {
            throw new DuplicateResourceException("Unit already exists with symbol: " + symbol);
        }
        unit.setName(name);
        unit.setSymbol(symbol);
        unit.setDescription(request.getDescription());
        if (request.getActive() != null) {
            unit.setActive(request.getActive());
        }
        return toResponse(unitRepository.save(unit));
    }

    @Transactional
    public void deactivate(Long id) {
        Unit unit = findEntity(id);
        unit.setActive(false);
        unitRepository.save(unit);
    }

    public Unit findEntity(Long id) {
        return unitRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Unit", "id", id));
    }

    public UnitResponse toResponse(Unit u) {
        return UnitResponse.builder()
                .id(u.getId())
                .name(u.getName())
                .symbol(u.getSymbol())
                .description(u.getDescription())
                .active(u.getActive())
                .createdAt(u.getCreatedAt())
                .updatedAt(u.getUpdatedAt())
                .build();
    }
}
