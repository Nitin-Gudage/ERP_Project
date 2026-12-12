package com.erp.user.dto;

import com.erp.common.enums.RoleName;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

@Data
@Builder
public class UserResponse {
    private Long id;
    private String employeeCode;
    private String username;
    private String email;
    private String personalEmail;
    private String firstName;
    private String lastName;
    private String gender;
    private LocalDate dateOfBirth;
    private String fullName;
    private String phone;
    private String department;
    private String designation;
    private LocalDate joiningDate;
    private LocalDate leavingDate;
    private String address;
    private Boolean active;
    private Set<RoleName> roles;
    private LocalDateTime lastLoginAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
