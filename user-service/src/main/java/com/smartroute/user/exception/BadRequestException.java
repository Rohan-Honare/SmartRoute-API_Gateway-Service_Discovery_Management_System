package com.smartroute.user.exception;

/** Thrown when the request is syntactically fine but not acceptable (HTTP 400). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
