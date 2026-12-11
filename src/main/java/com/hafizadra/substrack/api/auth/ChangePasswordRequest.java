package com.hafizadra.substrack.api.auth;

import com.hafizadra.substrack.api.common.validation.MaxUtf8Bytes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body PUT /api/v1/auth/me/password (US-17 PR-3, PR-6).
 *
 * <p>Aturan dan pesan {@code newPassword} sama persis dengan RegisterRequest.password
 * (dijaga test refleksi ProfileRequestTest), jadi pesan dari HP dan server sama.
 * Kedua password tidak di-trim.
 */
public record ChangePasswordRequest(
    @NotBlank(message = "Password saat ini wajib diisi")
    String currentPassword,

    @NotBlank(message = "Password wajib diisi")
    @Size(min = 8, max = 64, message = "Password minimal 8 dan maksimal 64 karakter")
    @MaxUtf8Bytes(value = 72, message = "Password terlalu panjang. Kurangi huruf khusus atau emoji.")
    String newPassword
) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=***, newPassword=***]";
    }
}
