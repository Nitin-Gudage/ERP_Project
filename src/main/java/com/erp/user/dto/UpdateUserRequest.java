package com.erp.user.dto;

import com.erp.common.enums.RoleName;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;
import java.util.Set;

@Data
public class UpdateUserRequest {

    @Size(max = 50, message = "Employee code must not exceed 50 characters")
    private String employeeCode;

    @Size(max = 80, message = "First name must not exceed 80 characters")
    private String firstName;

    @Size(max = 80, message = "Last name must not exceed 80 characters")
    private String lastName;

    @Size(max = 20, message = "Gender must not exceed 20 characters")
    private String gender;

    private LocalDate dateOfBirth;

    @Size(max = 120, message = "Full name must not exceed 120 characters")
    private String fullName;

    @Email(message = "Invalid email format")
    @Size(max = 120, message = "Email must not exceed 120 characters")
    private String email;

    @Email(message = "Invalid personal email format")
    @Size(max = 120, message = "Personal email must not exceed 120 characters")
    private String personalEmail;

    @Size(max = 30, message = "Contact number must not exceed 30 characters")
    private String phone;

    @Size(max = 100, message = "Department must not exceed 100 characters")
    private String department;

    @Size(max = 100, message = "Designation must not exceed 100 characters")
    private String designation;

    private LocalDate joiningDate;

    private LocalDate leavingDate;

    @Size(max = 500, message = "Address must not exceed 500 characters")
    private String address;

    private Boolean active;

    @NotEmpty(message = "Exactly one role must be assigned")
    private Set<RoleName> roles;
}
