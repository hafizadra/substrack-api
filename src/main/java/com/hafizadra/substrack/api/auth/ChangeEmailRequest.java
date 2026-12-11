package com.hafizadra.substrack.api.auth;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body PUT /api/v1/auth/me/email (US-17 PR-3, PR-4, PR-5).
 *
 * <p>Aturan dan pesan {@code email} sama persis dengan RegisterRequest (dijaga test
 * refleksi ProfileRequestTest). {@code currentPassword} hanya wajib diisi: password yang
 * terlalu panjang dijawab "Password saat ini salah" oleh ProfileService.
 */
public record ChangeEmailRequest(
    @NotBlank(message = "Email wajib diisi")
    @Size(max = 254, message = "Email maksimal 254 karakter")
    @Email(message = "Format email tidak valid")
    String email,

    @NotBlank(message = "Password saat ini wajib diisi")
    String currentPassword
) {

    /** Normalisasi sama dengan RegisterRequest; password tidak di-trim. */
    public ChangeEmailRequest {
        if (email != null) {
            email = email.trim().toLowerCase(Locale.ROOT);
        }
    }

    /** toString bawaan record mencetak semua isi; Spring mencetaknya di log DEBUG. */
    @Override
    public String toString() {
        return "ChangeEmailRequest[email=" + email + ", currentPassword=***]";
    }
}
