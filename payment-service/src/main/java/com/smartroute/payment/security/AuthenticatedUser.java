package com.smartroute.payment.security;

import com.smartroute.payment.exception.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * The caller as seen by the service layer: user id from the JWT subject, admin flag from the
 * ROLE_ADMIN authority (built from the "roles" claim by the JwtAuthenticationConverter).
 */
public record AuthenticatedUser(Long id, boolean admin) {

    public static AuthenticatedUser of(Jwt jwt, Authentication authentication) {
        Long userId;
        try {
            userId = Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw new ForbiddenException("Token subject is not a valid user id");
        }
        boolean isAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return new AuthenticatedUser(userId, isAdmin);
    }
}
