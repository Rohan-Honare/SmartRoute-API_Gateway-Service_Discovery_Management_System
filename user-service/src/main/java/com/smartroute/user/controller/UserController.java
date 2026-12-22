package com.smartroute.user.controller;

import com.smartroute.user.dto.ChangePasswordRequest;
import com.smartroute.user.dto.PageResponse;
import com.smartroute.user.dto.UpdateProfileRequest;
import com.smartroute.user.dto.UpdateRolesRequest;
import com.smartroute.user.dto.UpdateStatusRequest;
import com.smartroute.user.dto.UserResponse;
import com.smartroute.user.exception.UnauthorizedException;
import com.smartroute.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Own-profile endpoints (/me, any logged-in user) and user administration (ADMIN only; the role
 * check is done in SecurityConfig). The caller's id is the JWT subject ({@code @AuthenticationPrincipal}).
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.getProfile(currentUserId(jwt));
    }

    @PutMapping("/me")
    public UserResponse updateMe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(currentUserId(jwt), request);
    }

    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest request) {
        userService.changePassword(currentUserId(jwt), request);
    }

    @GetMapping
    public PageResponse<UserResponse> list(
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "role", required = false) String role,
            @RequestParam(name = "enabled", required = false) Boolean enabled,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "sort", defaultValue = "createdAt,desc") String sort) {
        return userService.search(search, role, enabled, page, size, sort);
    }

    @GetMapping("/{id}")
    public UserResponse get(@PathVariable("id") Long id) {
        return userService.getById(id);
    }

    @PutMapping("/{id}/roles")
    public UserResponse updateRoles(@PathVariable("id") Long id, @Valid @RequestBody UpdateRolesRequest request) {
        return userService.updateRoles(id, request);
    }

    @PutMapping("/{id}/status")
    public UserResponse updateStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") Long id,
                                     @Valid @RequestBody UpdateStatusRequest request) {
        return userService.updateStatus(id, request.enabled(), currentUserId(jwt));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable("id") Long id) {
        userService.delete(id, currentUserId(jwt));
    }

    private static Long currentUserId(Jwt jwt) {
        try {
            return Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw new UnauthorizedException("Invalid token");
        }
    }
}
