package com.erp.employee.service;

import com.erp.common.dto.PageResponse;
import com.erp.common.utils.PaginationUtils;
import com.erp.employee.dto.EmployeeRequest;
import com.erp.employee.dto.EmployeeResponse;
import com.erp.exception.BadRequestException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.user.entity.User;
import com.erp.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Employees and Users are unified in the `users` table.
 * This service provides backward-compatible read access on /api/v1/employees
 * backed directly by UserRepository so both endpoints return identical records.
 */
@Service
@RequiredArgsConstructor
public class EmployeeService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PageResponse<EmployeeResponse> getEmployees(
            String search, String department, Boolean active,
            int page, int size, String sortBy, String sortDir) {
        String effectiveSearch = (search != null && !search.isBlank()) ? search : department;
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<EmployeeResponse> result = userRepository.searchUsers(effectiveSearch, active, pageable)
                .map(this::toResponse);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", id));
        return toResponse(user);
    }

    @Transactional
    public EmployeeResponse create(EmployeeRequest request) {
        throw new BadRequestException("Employees and Users are unified. Please create staff accounts from Employees & Users (/api/v1/auth/register).");
    }

    @Transactional
    public EmployeeResponse update(Long id, EmployeeRequest request) {
        throw new BadRequestException("Employees and Users are unified. Please update staff accounts from Employees & Users (/api/v1/users/{id}).");
    }

    @Transactional
    public void deactivate(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee", "id", id));
        user.setActive(false);
        user.incrementTokenVersion();
        userRepository.save(user);
    }

    public EmployeeResponse toResponse(User u) {
        return EmployeeResponse.builder()
                .id(u.getId())
                .employeeCode(u.getEmployeeCode())
                .name(u.getFullName())
                .phone(u.getPhone())
                .email(u.getEmail())
                .department(u.getDepartment())
                .designation(u.getDesignation())
                .joiningDate(u.getJoiningDate())
                .active(u.getActive())
                .createdAt(u.getCreatedAt())
                .updatedAt(u.getUpdatedAt())
                .build();
    }
}
