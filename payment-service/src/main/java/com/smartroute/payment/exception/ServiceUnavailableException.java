package com.smartroute.payment.exception;

/** Maps to HTTP 503. Thrown when a downstream service (order-service) cannot be reached or fails. */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }

    public ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
