package com.smartroute.user.dto;

/** Result of a successful login: the JWT, its lifetime in seconds and the user. */
public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UserResponse user) {

    public static LoginResponse bearer(String accessToken, long expiresIn, UserResponse user) {
        return new LoginResponse(accessToken, "Bearer", expiresIn, user);
    }
}
