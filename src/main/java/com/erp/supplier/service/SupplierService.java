package com.erp.supplier.service;

import com.erp.common.dto.PageResponse;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.supplier.dto.SupplierRequest;
import com.erp.supplier.dto.SupplierResponse;
import com.erp.supplier.entity.Supplier;
import com.erp.supplier.repository.SupplierRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SupplierService {

    private final SupplierRepository supplierRepository;

    @Transactional(readOnly = true)
    public PageResponse<SupplierResponse> getSuppliers(String search, Boolean active, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<SupplierResponse> result = supplierRepository.search(search, active, pageable).map(this::toResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public SupplierResponse getById(Long id) {
        return toResponse(findEntity(id));
    }

    @Transactional
    public SupplierResponse create(SupplierRequest request) {
        String code = request.getSupplierCode().trim().toUpperCase();
        if (supplierRepository.existsBySupplierCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Supplier already exists with code: " + code);
        }
        Supplier supplier = Supplier.builder()
                .supplierCode(code)
                .name(request.getName().trim())
                .contactPerson(request.getContactPerson())
                .phone(request.getPhone().trim())
                .email(request.getEmail() != null ? request.getEmail().trim().toLowerCase() : null)
                .address(request.getAddress())
                .gstNumber(normalizeGst(request.getGstNumber()))
                .active(request.getActive() == null || request.getActive())
                .build();
        return toResponse(supplierRepository.save(supplier));
    }

    @Transactional
    public SupplierResponse update(Long id, SupplierRequest request) {
        Supplier supplier = findEntity(id);
        String code = request.getSupplierCode().trim().toUpperCase();
        if (supplierRepository.existsBySupplierCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DuplicateResourceException("Supplier already exists with code: " + code);
        }
        supplier.setSupplierCode(code);
        supplier.setName(request.getName().trim());
        supplier.setContactPerson(request.getContactPerson());
        supplier.setPhone(request.getPhone().trim());
        supplier.setEmail(request.getEmail() != null ? request.getEmail().trim().toLowerCase() : null);
        supplier.setAddress(request.getAddress());
        supplier.setGstNumber(normalizeGst(request.getGstNumber()));
        if (request.getActive() != null) {
            supplier.setActive(request.getActive());
        }
        return toResponse(supplierRepository.save(supplier));
    }

    @Transactional
    public void deactivate(Long id) {
        Supplier supplier = findEntity(id);
        supplier.setActive(false);
        supplierRepository.save(supplier);
    }

    public Supplier findEntity(Long id) {
        return supplierRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Supplier", "id", id));
    }

    private String normalizeGst(String gst) {
        return (gst == null || gst.isBlank()) ? null : gst.trim().toUpperCase();
    }

    public SupplierResponse toResponse(Supplier s) {
        return SupplierResponse.builder()
                .id(s.getId())
                .supplierCode(s.getSupplierCode())
                .name(s.getName())
                .contactPerson(s.getContactPerson())
                .phone(s.getPhone())
                .email(s.getEmail())
                .address(s.getAddress())
                .gstNumber(s.getGstNumber())
                .active(s.getActive())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}
