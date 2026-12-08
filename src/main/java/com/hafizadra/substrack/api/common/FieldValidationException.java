package com.hafizadra.substrack.api.common;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * Kesalahan validasi yang ditemukan Service (aturan antarkolom atau data di database),
 * dijawab dengan format yang sama persis seperti kesalahan anotasi {@code @Valid}:
 * 400 {@code VALIDATION} dengan {@code errors} berisi satu pesan per kolom.
 */
public class FieldValidationException extends ApiException {

    private final Map<String, String> errors;

    public FieldValidationException(Map<String, String> errors) {
        super(HttpStatus.BAD_REQUEST, "VALIDATION", "Data tidak valid");
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
