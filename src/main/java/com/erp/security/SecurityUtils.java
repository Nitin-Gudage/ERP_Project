package com.erp.security;

import com.erp.exception.UnauthorizedException;
import com.erp.user.entity.User;
import com.erp.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class SecurityUtils {

    private final UserRepository userRepository;

    public CustomUserDetails getCurrentUserDetails() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new UnauthorizedException("User is not authenticated");
        }
        return userDetails;
    }

    public Long getCurrentUserId() {
        return getCurrentUserDetails().getId();
    }

    public boolean isSalesOnly() {
        Set<String> authorities = getCurrentUserDetails().getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        return authorities.contains("ROLE_SALES")
                && !authorities.contains("ROLE_ADMIN")
                && !authorities.contains("ROLE_MANAGER")
                && !authorities.contains("ROLE_PRODUCTION")
                && !authorities.contains("ROLE_WAREHOUSE");
    }

    public User getCurrentUser() {
        Long userId = getCurrentUserId();
        return userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("Authenticated user no longer exists"));
    }
}
