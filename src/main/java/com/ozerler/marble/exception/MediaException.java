package com.ozerler.marble.exception;

import org.springframework.http.HttpStatus;

/**
 * A media operation that the API should report with a specific HTTP status.
 */
public class MediaException extends RuntimeException {

    private final HttpStatus status;

    public MediaException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public MediaException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
