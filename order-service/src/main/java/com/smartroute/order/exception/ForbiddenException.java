package com.smartroute.order.exception;

/** Maps to HTTP 403 (caller is not the owner of the order and not an admin). */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
