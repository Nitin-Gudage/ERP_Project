package com.erp.customer.service;

import com.erp.common.dto.PageResponse;
import com.erp.common.utils.PaginationUtils;
import com.erp.customer.dto.CustomerRequest;
import com.erp.customer.dto.CustomerResponse;
import com.erp.customer.entity.Customer;
import com.erp.customer.repository.CustomerRepository;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CustomerService {

    private final CustomerRepository customerRepository;

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> getCustomers(String search, Boolean active, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<CustomerResponse> result = customerRepository.search(search, active, pageable).map(this::toResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getById(Long id) {
        return toResponse(findEntity(id));
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        String code = request.getCustomerCode().trim().toUpperCase();
        if (customerRepository.existsByCustomerCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Customer already exists with code: " + code);
        }
        Customer customer = Customer.builder()
                .customerCode(code)
                .name(request.getName().trim())
                .contactPerson(request.getContactPerson())
                .phone(request.getPhone().trim())
                .email(request.getEmail() != null ? request.getEmail().trim().toLowerCase() : null)
                .address(request.getAddress())
                .gstNumber(normalizeGst(request.getGstNumber()))
                .active(request.getActive() == null || request.getActive())
                .build();
        return toResponse(customerRepository.save(customer));
    }

    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request) {
        Customer customer = findEntity(id);
        String code = request.getCustomerCode().trim().toUpperCase();
        if (customerRepository.existsByCustomerCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DuplicateResourceException("Customer already exists with code: " + code);
        }
        customer.setCustomerCode(code);
        customer.setName(request.getName().trim());
        customer.setContactPerson(request.getContactPerson());
        customer.setPhone(request.getPhone().trim());
        customer.setEmail(request.getEmail() != null ? request.getEmail().trim().toLowerCase() : null);
        customer.setAddress(request.getAddress());
        customer.setGstNumber(normalizeGst(request.getGstNumber()));
        if (request.getActive() != null) {
            customer.setActive(request.getActive());
        }
        return toResponse(customerRepository.save(customer));
    }

    @Transactional
    public void deactivate(Long id) {
        Customer customer = findEntity(id);
        customer.setActive(false);
        customerRepository.save(customer);
    }

    public Customer findEntity(Long id) {
        return customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Customer", "id", id));
    }

    private String normalizeGst(String gst) {
        return (gst == null || gst.isBlank()) ? null : gst.trim().toUpperCase();
    }

    public CustomerResponse toResponse(Customer c) {
        return CustomerResponse.builder()
                .id(c.getId())
                .customerCode(c.getCustomerCode())
                .name(c.getName())
                .contactPerson(c.getContactPerson())
                .phone(c.getPhone())
                .email(c.getEmail())
                .address(c.getAddress())
                .gstNumber(c.getGstNumber())
                .active(c.getActive())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }
}
