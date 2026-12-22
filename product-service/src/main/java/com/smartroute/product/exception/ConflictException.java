package com.smartroute.product.exception;

/** Thrown when the request conflicts with current state (duplicate, insufficient stock); mapped to HTTP 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
