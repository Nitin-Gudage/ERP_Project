package com.erp.user.service;

import com.erp.common.dto.PageResponse;
import com.erp.common.enums.RoleName;
import com.erp.common.utils.PaginationUtils;
import com.erp.exception.BadRequestException;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.ResourceNotFoundException;
import com.erp.role.entity.Role;
import com.erp.role.repository.RoleRepository;
import com.erp.user.dto.UpdateUserRequest;
import com.erp.user.dto.UserResponse;
import com.erp.user.entity.User;
import com.erp.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> getUsers(String search, Boolean active, int page, int size, String sortBy, String sortDir) {
        Pageable pageable = PaginationUtils.createPageable(page, size, sortBy, sortDir);
        Page<UserResponse> users = userRepository.searchUsers(search, active, pageable).map(this::toResponse);
        return PageResponse.from(users);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        return toResponse(findUserEntity(id));
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findUserEntity(id);

        if (request.getRoles() == null || request.getRoles().size() != 1) {
            throw new BadRequestException("Exactly one role must be assigned per employee/user");
        }
        RoleName assignedRole = request.getRoles().iterator().next();
        Set<Role> resolvedRoles = resolveRoles(request.getRoles());

        // Resolve first name, last name, and full name cleanly
        String firstName = request.getFirstName() != null ? request.getFirstName().trim() : user.getFirstName();
        String lastName = request.getLastName() != null ? request.getLastName().trim() : user.getLastName();
        String fullName = buildFullName(firstName, lastName, request.getFullName());
        if (fullName.isBlank()) {
            throw new BadRequestException("Employee first name and last name are required");
        }

        String normalizedPersonalEmail = request.getPersonalEmail() != null && !request.getPersonalEmail().isBlank()
                ? request.getPersonalEmail().trim().toLowerCase()
                : null;
        String normalizedPhone = request.getPhone() != null && !request.getPhone().isBlank()
                ? request.getPhone().trim()
                : null;
        LocalDate effectiveDob = request.getDateOfBirth() != null ? request.getDateOfBirth() : user.getDateOfBirth();

        if (normalizedPersonalEmail != null
                && userRepository.existsByPersonalEmailIgnoreCaseAndIdNot(normalizedPersonalEmail, id)) {
            throw new DuplicateResourceException(
                    "Another employee with personal email '" + normalizedPersonalEmail + "' already exists");
        }
        if (normalizedPhone != null && userRepository.existsByPhoneAndIdNot(normalizedPhone, id)) {
            throw new DuplicateResourceException(
                    "Another employee with contact number '" + normalizedPhone + "' already exists");
        }
        if (effectiveDob != null
                && !firstName.isBlank()
                && !lastName.isBlank()
                && userRepository.existsByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirthAndIdNot(
                        firstName, lastName, effectiveDob, id)) {
            throw new DuplicateResourceException(
                    "Another employee named '" + fullName + "' with the same date of birth already exists");
        }

        // Company email and username are auto-generated and immutable (not editable)
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setFullName(fullName);
        if (request.getGender() != null) {
            user.setGender(request.getGender().isBlank() ? null : request.getGender().trim().toUpperCase());
        }
        if (request.getDateOfBirth() != null) {
            user.setDateOfBirth(request.getDateOfBirth());
        }
        if (request.getPersonalEmail() != null) {
            user.setPersonalEmail(normalizedPersonalEmail);
        }
        user.setPhone(normalizedPhone);
        // Department is automatically derived from the single assigned role
        user.setDepartment(departmentForRole(assignedRole));
        user.setDesignation(request.getDesignation() != null ? request.getDesignation().trim() : null);
        if (request.getJoiningDate() != null) {
            user.setJoiningDate(request.getJoiningDate());
        }
        user.setAddress(request.getAddress() != null ? request.getAddress().trim() : null);

        if (request.getActive() != null) {
            boolean nextActive = request.getActive();
            user.setActive(nextActive);
            if (!nextActive) {
                if (request.getLeavingDate() == null && user.getLeavingDate() == null) {
                    throw new BadRequestException("Leaving date is required when disabling an employee");
                }
                user.setLeavingDate(request.getLeavingDate() != null ? request.getLeavingDate() : user.getLeavingDate());
                user.incrementTokenVersion();
            } else {
                user.setLeavingDate(null);
            }
        } else if (request.getLeavingDate() != null) {
            user.setLeavingDate(request.getLeavingDate());
        }

        user.setRoles(resolvedRoles);
        return toResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse deactivateUser(Long id, LocalDate leavingDate) {
        User user = findUserEntity(id);
        user.setActive(false);
        user.setLeavingDate(leavingDate != null ? leavingDate : LocalDate.now());
        user.incrementTokenVersion();
        return toResponse(userRepository.save(user));
    }

    public User findUserEntity(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
    }

    public Set<Role> resolveRoles(Set<RoleName> roleNames) {
        return roleNames.stream()
                .map(name -> roleRepository.findByName(name)
                        .orElseThrow(() -> new ResourceNotFoundException("Role", "name", name)))
                .collect(Collectors.toSet());
    }

    /** Maps each single ERP role to its official Department name automatically. */
    public String departmentForRole(RoleName roleName) {
        return switch (roleName) {
            case ADMIN -> "System Administrator";
            case MANAGER -> "Management";
            case SALES -> "Sales";
            case PRODUCTION -> "Production";
            case QA -> "Quality Assurance";
            case WAREHOUSE -> "Warehouse";
        };
    }

    /** Builds a clean full name from firstName + lastName (falling back to fullName if needed). */
    public String buildFullName(String firstName, String lastName, String fallbackFullName) {
        String f = firstName != null ? firstName.trim() : "";
        String l = lastName != null ? lastName.trim() : "";
        String combined = (f + " " + l).trim();
        if (!combined.isBlank()) {
            return combined;
        }
        return fallbackFullName != null ? fallbackFullName.trim() : "";
    }

    /** Auto-generates unique username: firstname+lastname+empCodeDigits (e.g., nitingudage001) */
    public String generateUniqueUsername(String firstName, String lastName, String empCode) {
        String namePart = ((firstName != null ? firstName : "") + (lastName != null ? lastName : ""))
                .toLowerCase()
                .replaceAll("[^a-z0-9]", "");
        if (namePart.isBlank()) {
            namePart = "employee";
        }
        String digits = empCode != null ? empCode.replaceAll("[^0-9]", "") : "";
        String base = namePart + digits;
        String candidate = base;
        int suffix = 2;
        while (userRepository.existsByUsernameIgnoreCase(candidate)) {
            candidate = base + suffix;
            suffix++;
        }
        return candidate;
    }

    /** Auto-generates unique company email: username@companyname.in (e.g., nitingudage001@voltcraft.in) */
    public String generateUniqueCompanyEmail(String username, String companyName) {
        String localBase = (username != null ? username : "employee")
                .toLowerCase()
                .replaceAll("[^a-z0-9._-]", "");
        if (localBase.isBlank()) {
            localBase = "employee";
        }
        String domainBase = (companyName != null && !companyName.isBlank() ? companyName : "voltcraft")
                .toLowerCase()
                .replaceAll("[^a-z0-9]", "");
        if (domainBase.isBlank()) {
            domainBase = "voltcraft";
        }
        String domain = domainBase + ".in";
        String candidate = localBase + "@" + domain;
        int suffix = 2;
        while (userRepository.existsByEmailIgnoreCase(candidate)) {
            candidate = localBase + suffix + "@" + domain;
            suffix++;
        }
        return candidate;
    }

    /** Generates the next sequential employee code (E-001, E-002, ...). */
    public String generateNextEmployeeCode() {
        long nextSeq = userRepository.count() + 1;
        String candidate = String.format("E-%03d", nextSeq);
        while (userRepository.existsByEmployeeCodeIgnoreCase(candidate)) {
            nextSeq++;
            candidate = String.format("E-%03d", nextSeq);
        }
        return candidate;
    }

    public UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .employeeCode(user.getEmployeeCode())
                .username(user.getUsername())
                .email(user.getEmail())
                .personalEmail(user.getPersonalEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .gender(user.getGender())
                .dateOfBirth(user.getDateOfBirth())
                .fullName(user.getFullName())
                .phone(user.getPhone())
                .department(user.getDepartment())
                .designation(user.getDesignation())
                .joiningDate(user.getJoiningDate())
                .leavingDate(user.getLeavingDate())
                .address(user.getAddress())
                .active(user.getActive())
                .roles(user.getRoles().stream().map(Role::getName).collect(Collectors.toSet()))
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
