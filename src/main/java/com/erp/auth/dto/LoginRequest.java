package com.erp.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "Username or company email is required")
    @JsonAlias({"email", "companyEmail", "identifier"})
    private String username;

    @NotBlank(message = "Password is required")
    private String password;
}
