package com.smartroute.product.exception;

/** Thrown when a dependency is unavailable; mapped to HTTP 503. */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
