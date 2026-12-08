package com.hafizadra.substrack.api.auth;

import org.springframework.http.HttpStatus;

import com.hafizadra.substrack.api.common.ApiException;

/** US-01: email ganda ditolak dengan pesan "Email sudah digunakan". */
public class EmailTakenException extends ApiException {

    public EmailTakenException() {
        super(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email sudah digunakan");
    }
}
