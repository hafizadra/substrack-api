package com.hafizadra.substrack.api.auth;

import org.springframework.http.HttpStatus;

import com.hafizadra.substrack.api.common.ApiException;

/**
 * US-01: login gagal. Dipakai untuk email tidak terdaftar maupun password salah,
 * jadi respons keduanya identik dan keberadaan akun tidak bisa ditebak.
 */
public class InvalidCredentialsException extends ApiException {

    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email atau password salah");
    }
}
