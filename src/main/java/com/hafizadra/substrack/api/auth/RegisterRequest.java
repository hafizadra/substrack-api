package com.hafizadra.substrack.api.auth;

import java.util.Locale;

import com.hafizadra.substrack.api.common.validation.MaxUtf8Bytes;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body POST /api/v1/auth/register (US-01).
 *
 * <p>@Size menghitung unit UTF-16, sama seperti String.length di Dart, sehingga
 * batas 8–64 di server sama dengan validasi form di aplikasi.
 */
public record RegisterRequest(
    @NotBlank(message = "Email wajib diisi")
    @Size(max = 254, message = "Email maksimal 254 karakter")
    @Email(message = "Format email tidak valid")
    String email,

    @NotBlank(message = "Password wajib diisi")
    @Size(min = 8, max = 64, message = "Password minimal 8 dan maksimal 64 karakter")
    @MaxUtf8Bytes(value = 72, message = "Password terlalu panjang. Kurangi huruf khusus atau emoji.")
    String password
) {

    /**
     * Normalisasi email terjadi sebelum validasi, jadi @Email memeriksa email yang
     * sudah bersih dan " Budi@Mail.com" dianggap sama dengan "budi@mail.com".
     * Email null dibiarkan null supaya @NotBlank yang melaporkannya (400 VALIDATION).
     * Locale.ROOT mencegah "I" menjadi "ı" bila locale mesin berbahasa Turki.
     * Password tidak di-trim: spasi adalah bagian dari password.
     */
    public RegisterRequest {
        if (email != null) {
            email = email.trim().toLowerCase(Locale.ROOT);
        }
    }

    /** toString bawaan record mencetak semua isi; Spring mencetaknya di log DEBUG. */
    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", password=***]";
    }
}
