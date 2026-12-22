package com.smartroute.user.exception;

/** Thrown when credentials are wrong or missing (HTTP 401), e.g. failed login. */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
