package com.smartroute.order.security;

import com.smartroute.order.exception.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

/** The caller as seen by the order service: id and email from the JWT, admin flag from authorities. */
public record CurrentUser(Long id, String email, boolean admin) {

    public static CurrentUser from(Jwt jwt, Authentication authentication) {
        long userId;
        try {
            userId = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw new ForbiddenException("Token subject is not a valid user id");
        }
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        return new CurrentUser(userId, jwt.getClaimAsString("email"), admin);
    }
}
