package com.hafizadra.substrack.api.auth;

import java.util.Locale;

import jakarta.validation.constraints.NotBlank;

/**
 * Body POST /api/v1/auth/login (US-01).
 *
 * <p>Sengaja hanya memeriksa "wajib diisi". Format email atau panjang password yang
 * salah dijawab 401 "Email atau password salah", bukan 400, supaya respons tidak
 * memberi petunjuk tambahan tentang akun yang ada.
 */
public record LoginRequest(
    @NotBlank(message = "Email wajib diisi")
    String email,

    @NotBlank(message = "Password wajib diisi")
    String password
) {

    /** Normalisasi sama dengan RegisterRequest; password tidak di-trim. */
    public LoginRequest {
        if (email != null) {
            email = email.trim().toLowerCase(Locale.ROOT);
        }
    }

    @Override
    public String toString() {
        return "LoginRequest[email=" + email + ", password=***]";
    }
}
