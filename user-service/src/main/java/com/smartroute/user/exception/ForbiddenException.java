package com.smartroute.user.exception;

/** Thrown when the caller is known but not allowed to do this (HTTP 403), e.g. disabled account. */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
