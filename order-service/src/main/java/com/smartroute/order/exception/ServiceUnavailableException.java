package com.smartroute.order.exception;

/** Maps to HTTP 503 (product-service is down, slow or returned something unusable). */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
