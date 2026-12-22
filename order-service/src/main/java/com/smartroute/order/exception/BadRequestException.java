package com.smartroute.order.exception;

/** Maps to HTTP 400 (bad sort field, status not allowed for the endpoint). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
