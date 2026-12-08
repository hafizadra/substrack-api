package com.hafizadra.substrack.api.common;

import org.springframework.http.HttpStatus;

/**
 * Kesalahan bisnis yang sudah diketahui, misalnya email ganda. GlobalExceptionHandler
 * mengubahnya menjadi ProblemDetail dengan {@code code} dan pesan bahasa Indonesia.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    protected ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
