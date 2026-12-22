package com.smartroute.order.exception;

/** Maps to HTTP 409 (invalid state transition, insufficient stock). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
