package com.smartroute.gateway.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.server.ResponseStatusException;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

/**
 * Single place that decides which HTTP status and message an exception maps to.
 * Used by the global error handler and by the request logging filter so both agree.
 */
public final class ErrorStatusMapper {

    private ErrorStatusMapper() {
    }

    public static HttpStatusCode statusFor(Throwable ex) {
        if (ex instanceof ResponseStatusException rse) {
            return rse.getStatusCode();
        }
        if (ex instanceof TimeoutException) {
            return HttpStatus.GATEWAY_TIMEOUT;
        }
        if (ex instanceof ConnectException) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        Throwable cause = ex.getCause();
        if (cause != null && cause != ex) {
            if (cause instanceof TimeoutException || cause instanceof ConnectException) {
                return statusFor(cause);
            }
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    /** Client safe message: never exposes stack traces or internal exception texts for 500. */
    public static String messageFor(Throwable ex, HttpStatusCode status) {
        if (ex instanceof ResponseStatusException rse && rse.getReason() != null && !rse.getReason().isBlank()) {
            return rse.getReason();
        }
        int code = status.value();
        if (code == 404) {
            return "Resource not found";
        }
        if (code == 503) {
            return "Service temporarily unavailable";
        }
        if (code == 504) {
            return "Gateway timeout";
        }
        if (code >= 500) {
            return "Internal server error";
        }
        HttpStatus resolved = HttpStatus.resolve(code);
        return resolved != null ? resolved.getReasonPhrase() : "Request failed";
    }
}
