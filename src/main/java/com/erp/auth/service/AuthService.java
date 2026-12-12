package com.erp.auth.service;

import com.erp.audit.service.AuditService;
import com.erp.auth.dto.*;
import com.erp.auth.entity.PasswordResetToken;
import com.erp.auth.repository.PasswordResetTokenRepository;
import com.erp.exception.BadRequestException;
import com.erp.exception.DuplicateResourceException;
import com.erp.exception.UnauthorizedException;
import com.erp.role.entity.Role;
import com.erp.security.CustomUserDetails;
import com.erp.security.JwtService;
import com.erp.security.SecurityUtils;
import com.erp.user.dto.UserResponse;
import com.erp.user.entity.User;
import com.erp.user.repository.UserRepository;
import com.erp.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Handles all authentication flows:
 * - Login (verifies username/password and issues a signed JWT access token)
 * - Register (Admin creates new user accounts with assigned roles)
 * - Logout (increments tokenVersion so old JWT tokens immediately stop working)
 * - Change password, Forgot password, and Reset password
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final UserService userService;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SecurityUtils securityUtils;
    private final AuditService auditService;

    @Value("${app.password-reset.token-expiration-minutes:30}")
    private long resetTokenExpirationMinutes;

    @Value("${app.password-reset.expose-token-in-response:false}")
    private boolean exposeResetToken;

    @Transactional
    public AuthResponse login(LoginRequest request) {
        return login(request, null, null);
    }

    @Transactional
    public AuthResponse login(LoginRequest request, String clientIp, String userAgent) {
        String attemptedUsername = request.getUsername() != null ? request.getUsername().trim() : "";
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(attemptedUsername, request.getPassword()));
        } catch (AuthenticationException ex) {
            User matched = userRepository.findByUsernameIgnoreCase(attemptedUsername)
                    .or(() -> userRepository.findByEmailIgnoreCase(attemptedUsername))
                    .orElse(null);
            String docRef = matched != null && matched.getEmployeeCode() != null
                    ? matched.getEmployeeCode()
                    : attemptedUsername;
            String reason = ex.getMessage() != null && !ex.getMessage().isBlank() ? ex.getMessage() : "Invalid credentials";
            auditService.logAuthEvent(
                    "LOGIN_FAILED",
                    matched,
                    attemptedUsername,
                    docRef,
                    buildSessionDetails("Failed login attempt (" + reason + ")", matched, clientIp, userAgent));
            throw ex;
        }

        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        User user = userService.findUserEntity(userDetails.getId());
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        boolean loggedInByEmail = attemptedUsername.contains("@");
        String docRef = user.getEmployeeCode() != null && !user.getEmployeeCode().isBlank()
                ? user.getEmployeeCode()
                : user.getUsername();
        auditService.logAuthEvent(
                "LOGIN",
                user,
                user.getUsername(),
                docRef,
                buildSessionDetails(
                        loggedInByEmail ? "User logged in via company email" : "User logged in via username",
                        user, clientIp, userAgent));

        String token = jwtService.generateToken(new CustomUserDetails(user));
        return AuthResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .expiresInMs(jwtService.getExpirationMs())
                .user(userService.toResponse(user))
                .build();
    }

    @Transactional
    public UserResponse register(RegisterUserRequest request) {
        if (request.getRoles() == null || request.getRoles().size() != 1) {
            throw new BadRequestException("Exactly one role must be assigned per employee/user");
        }
        if (request.getConfirmPassword() != null && !request.getConfirmPassword().equals(request.getPassword())) {
            throw new BadRequestException("Password and Confirm Password do not match");
        }
        com.erp.common.enums.RoleName singleRole = request.getRoles().iterator().next();

        // Resolve first name, last name, and combined full name
        String firstName = request.getFirstName() != null ? request.getFirstName().trim() : "";
        String lastName = request.getLastName() != null ? request.getLastName().trim() : "";
        if (firstName.isBlank() && request.getFullName() != null && !request.getFullName().isBlank()) {
            String[] parts = request.getFullName().trim().split("\\s+", 2);
            firstName = parts[0];
            lastName = parts.length > 1 ? parts[1] : "";
        }
        String fullName = userService.buildFullName(firstName, lastName, request.getFullName());
        if (fullName.isBlank()) {
            throw new BadRequestException("Employee first name and last name are required");
        }

        String personalEmail = request.getPersonalEmail() != null && !request.getPersonalEmail().isBlank()
                ? request.getPersonalEmail().trim().toLowerCase()
                : null;
        String phone = request.getPhone() != null && !request.getPhone().isBlank()
                ? request.getPhone().trim()
                : null;
        String gender = request.getGender() != null && !request.getGender().isBlank()
                ? request.getGender().trim().toUpperCase()
                : null;

        // Prevent duplicate employee/user creation by personal email, contact number, or name + DOB
        if (personalEmail != null && userRepository.existsByPersonalEmailIgnoreCase(personalEmail)) {
            throw new DuplicateResourceException("An employee with personal email '" + personalEmail + "' already exists");
        }
        if (phone != null && userRepository.existsByPhone(phone)) {
            throw new DuplicateResourceException("An employee with contact number '" + phone + "' already exists");
        }
        if (request.getDateOfBirth() != null
                && !firstName.isBlank()
                && !lastName.isBlank()
                && userRepository.existsByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirth(
                        firstName, lastName, request.getDateOfBirth())) {
            throw new DuplicateResourceException(
                    "An employee named '" + fullName + "' with the same date of birth already exists");
        }

        // Always auto-generate sequential Employee Code (E-001, E-002, ...)
        String empCode = userService.generateNextEmployeeCode();

        // Always auto-generate immutable username (firstname+lastname+empCodeDigits) and company email (username@company.in)
        String normalizedUsername = userService.generateUniqueUsername(firstName, lastName, empCode);
        String normalizedEmail = userService.generateUniqueCompanyEmail(normalizedUsername, request.getCompanyName());

        // Automatically assign Department based on the single chosen role
        String department = userService.departmentForRole(singleRole);

        Set<Role> roles = userService.resolveRoles(request.getRoles());
        User user = User.builder()
                .employeeCode(empCode)
                .username(normalizedUsername)
                .email(normalizedEmail)
                .personalEmail(personalEmail)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .firstName(firstName)
                .lastName(lastName)
                .gender(gender)
                .dateOfBirth(request.getDateOfBirth())
                .fullName(fullName)
                .phone(phone)
                .department(department)
                .designation(request.getDesignation() != null ? request.getDesignation().trim() : null)
                .joiningDate(request.getJoiningDate() != null ? request.getJoiningDate() : java.time.LocalDate.now())
                .leavingDate(null)
                .address(request.getAddress() != null ? request.getAddress().trim() : null)
                .active(true)
                .tokenVersion(0L)
                .roles(roles)
                .build();

        return userService.toResponse(userRepository.save(user));
    }

    @Transactional
    public void logout() {
        logout(null, null);
    }

    @Transactional
    public void logout(String clientIp, String userAgent) {
        User currentUser = securityUtils.getCurrentUser();
        currentUser.incrementTokenVersion();
        userRepository.save(currentUser);

        String docRef = currentUser.getEmployeeCode() != null && !currentUser.getEmployeeCode().isBlank()
                ? currentUser.getEmployeeCode()
                : currentUser.getUsername();
        auditService.logAuthEvent(
                "LOGOUT",
                currentUser,
                currentUser.getUsername(),
                docRef,
                buildSessionDetails("User logged out (session invalidated)", currentUser, clientIp, userAgent));
    }

    private String buildSessionDetails(String summary, User user, String clientIp, String userAgent) {
        StringBuilder sb = new StringBuilder(summary);
        if (user != null) {
            String roles = user.getRoles() == null ? "" : user.getRoles().stream()
                    .map(r -> r.getName().name())
                    .sorted()
                    .collect(Collectors.joining(", "));
            if (!roles.isBlank()) {
                sb.append(" | Role: ").append(roles);
            }
            if (user.getDepartment() != null && !user.getDepartment().isBlank()) {
                sb.append(" | Dept: ").append(user.getDepartment());
            }
        }
        if (clientIp != null && !clientIp.isBlank()) {
            sb.append(" | IP: ").append(clientIp);
        }
        if (userAgent != null && !userAgent.isBlank()) {
            String compactUa = userAgent.trim();
            if (compactUa.length() > 120) {
                compactUa = compactUa.substring(0, 120) + "...";
            }
            sb.append(" | Client: ").append(compactUa);
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser() {
        return userService.toResponse(securityUtils.getCurrentUser());
    }

    @Transactional
    public void changePassword(ChangePasswordRequest request) {
        User currentUser = securityUtils.getCurrentUser();
        if (!passwordEncoder.matches(request.getCurrentPassword(), currentUser.getPasswordHash())) {
            throw new UnauthorizedException("Current password is incorrect");
        }
        if (passwordEncoder.matches(request.getNewPassword(), currentUser.getPasswordHash())) {
            throw new BadRequestException("New password must be different from the current password");
        }

        currentUser.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        currentUser.incrementTokenVersion();
        userRepository.save(currentUser);
    }

    @Transactional
    public ForgotPasswordResponse forgotPassword(ForgotPasswordRequest request) {
        Optional<User> userOpt = userRepository.findByEmailIgnoreCase(request.getEmail().trim());
        if (userOpt.isEmpty() || !Boolean.TRUE.equals(userOpt.get().getActive())) {
            return ForgotPasswordResponse.builder()
                    .instructions("If an active account exists with that email, a password reset token has been generated.")
                    .build();
        }

        User user = userOpt.get();
        String rawToken = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(resetTokenExpirationMinutes);

        PasswordResetToken resetToken = PasswordResetToken.builder()
                .user(user)
                .token(rawToken)
                .expiresAt(expiresAt)
                .used(false)
                .build();
        passwordResetTokenRepository.save(resetToken);

        log.info("Password reset token generated for user '{}' expiring at {}", user.getUsername(), expiresAt);

        return ForgotPasswordResponse.builder()
                .instructions("Password reset token generated. Submit it to /api/v1/auth/reset-password before expiration.")
                .resetToken(exposeResetToken ? rawToken : null)
                .expiresAt(expiresAt)
                .build();
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        PasswordResetToken resetToken = passwordResetTokenRepository.findByToken(request.getToken().trim())
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));

        if (Boolean.TRUE.equals(resetToken.getUsed()) || resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Password reset token has already been used or has expired");
        }

        User user = resetToken.getUser();
        if (!Boolean.TRUE.equals(user.getActive())) {
            throw new BadRequestException("Account is deactivated");
        }

        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        user.incrementTokenVersion();
        userRepository.save(user);

        resetToken.setUsed(true);
        passwordResetTokenRepository.save(resetToken);
    }
}
