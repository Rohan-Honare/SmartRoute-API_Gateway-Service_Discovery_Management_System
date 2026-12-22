package com.smartroute.product.exception;

/** Thrown when the caller is not allowed to do something; mapped to HTTP 403. */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
