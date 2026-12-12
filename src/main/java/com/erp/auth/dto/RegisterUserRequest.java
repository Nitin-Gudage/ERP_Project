package com.erp.auth.dto;

import com.erp.common.enums.RoleName;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;
import java.util.Set;

@Data
public class RegisterUserRequest {

    @Size(max = 50, message = "Employee code must not exceed 50 characters")
    private String employeeCode;

    @Size(max = 60, message = "Username must not exceed 60 characters")
    private String username;

    @Email(message = "Invalid email address")
    @Size(max = 120, message = "Email must not exceed 120 characters")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
    private String password;

    @Size(max = 100, message = "Confirm password must not exceed 100 characters")
    private String confirmPassword;

    @Size(max = 80, message = "First name must not exceed 80 characters")
    private String firstName;

    @Size(max = 80, message = "Last name must not exceed 80 characters")
    private String lastName;

    @Size(max = 20, message = "Gender must not exceed 20 characters")
    private String gender;

    private LocalDate dateOfBirth;

    @Size(max = 120, message = "Full name must not exceed 120 characters")
    private String fullName;

    @Size(max = 30, message = "Contact number must not exceed 30 characters")
    private String phone;

    @Email(message = "Invalid personal email address")
    @Size(max = 120, message = "Personal email must not exceed 120 characters")
    private String personalEmail;

    @Size(max = 100, message = "Department must not exceed 100 characters")
    private String department;

    @Size(max = 100, message = "Designation must not exceed 100 characters")
    private String designation;

    private LocalDate joiningDate;

    @Size(max = 500, message = "Address must not exceed 500 characters")
    private String address;

    @Size(max = 100, message = "Company name must not exceed 100 characters")
    private String companyName;

    @NotEmpty(message = "Exactly one role is required")
    private Set<RoleName> roles;
}
